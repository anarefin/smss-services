package com.smss.chassis.internal;

import com.smss.chassis.tenant.MaintenanceRole;
import com.smss.chassis.tenant.TenantDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/**
 * Not public API. The one shape every cross-tenant maintenance task (outbox and idempotency retention,
 * inbox gap sweep) uses instead of an RLS policy on a session setting:
 * <ul>
 *   <li>{@link #function}: a {@code SECURITY DEFINER} function owned by the service's maintenance role
 *       (NOLOGIN, no member role, see {@link MaintenanceRole}), with a fixed {@code search_path}, that
 *       refuses a tenant session, takes the cutoff as an argument and returns only what the job needs;</li>
 *   <li>{@link #tableAccess}: run by the table owner in its migration, grants the maintenance role the
 *       listed privileges and creates policies {@code TO} that role only. No session of the service
 *       role can use them: it cannot become the maintenance role.</li>
 * </ul>
 * {@link #onEveryPlacement} runs a job's function in every placement of the service (FR-PLT-010).
 */
public final class MaintenanceSql {

    /** Body guard: maintenance functions run without a tenant. */
    private static final String TENANT_GUARD = "  IF nullif(current_setting('" + TenantDataSource.TENANT_SETTING
            + "', true), '') IS NOT NULL THEN\n"
            + "    RAISE EXCEPTION 'smss maintenance functions run without a tenant' USING ERRCODE = '42501';\n"
            + "  END IF;\n";

    private MaintenanceSql() {
    }

    /** Maintenance role (and schema) of {@code serviceRole}. */
    public static String roleOf(String serviceRole) {
        return SqlIdentifiers.require("maintenance role", SqlIdentifiers.require("serviceRole", serviceRole)
                + MaintenanceRole.ROLE_SUFFIX);
    }

    /**
     * {@code CREATE OR REPLACE} of {@code maint.name(target_schema name, args)} as SECURITY DEFINER,
     * owned by {@code maint}, executable only by {@code serviceRole}. {@code body} is PL/pgSQL after
     * the tenant guard; it must qualify tables with {@code target_schema} (search_path is pg_catalog).
     */
    static String function(String maint, String serviceRole, String name, String args, String types, String returns,
            String declare, String body) {
        String signature = maint + "." + name + "(target_schema name" + (args.isEmpty() ? "" : ", " + args) + ")";
        String argTypes = maint + "." + name + "(name" + (types.isEmpty() ? "" : ", " + types) + ")";
        return String.join("\n",
                "CREATE OR REPLACE FUNCTION " + signature + " RETURNS " + returns,
                "LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, pg_temp AS $smss_fn$",
                declare.isEmpty() ? "" : "DECLARE " + declare,
                "BEGIN",
                TENANT_GUARD + body,
                "END $smss_fn$;",
                "ALTER FUNCTION " + argTypes + " OWNER TO " + maint + ";",
                "REVOKE ALL ON FUNCTION " + argTypes + " FROM PUBLIC;",
                "GRANT EXECUTE ON FUNCTION " + argTypes + " TO " + serviceRole + ";");
    }

    /** Body guard: {@code target_schema} must be on the maintenance role's allowlist. */
    private static String schemaGuard(String maint) {
        return "  IF NOT EXISTS (SELECT FROM " + maint + "." + MaintenanceRole.TARGET_SCHEMAS
                + " t WHERE t.schema_name = target_schema) THEN\n"
                + "    RAISE EXCEPTION 'schema % is not a maintenance target of " + maint + "', target_schema"
                + " USING ERRCODE = '42501';\n  END IF;\n";
    }

    /** Body guard: {@code max_rows} between 1 and the hard ceiling. */
    private static final String MAX_ROWS_GUARD = "  IF max_rows IS NULL OR max_rows < 1 OR max_rows > "
            + MaintenanceRole.MAX_ROWS_CEILING + " THEN\n"
            + "    RAISE EXCEPTION 'max_rows must be between 1 and " + MaintenanceRole.MAX_ROWS_CEILING
            + "' USING ERRCODE = '22023';\n  END IF;\n";

    private static final String CUTOFF_GUARD = "  IF cutoff IS NULL THEN\n"
            + "    RAISE EXCEPTION 'cutoff is required' USING ERRCODE = '22023';\n  END IF;\n";

    private static String interval(Duration d) {
        return "make_interval(secs => " + d.toSeconds() + ")";
    }

    /** Superuser SQL behind {@link MaintenanceRole#provisioningSql(String)}, with the [Default] bounds. */
    public static String provisioning(String serviceRole) {
        return provisioning(serviceRole, MaintenanceRole.DEFAULT_MIN_OUTBOX_RETENTION,
                MaintenanceRole.DEFAULT_GAP_TIMEOUT_FLOOR, List.of());
    }

    /**
     * Superuser SQL behind {@link MaintenanceRole#provisioningSql(String, Duration, Duration, String...)};
     * the caller validated the durations.
     */
    public static String provisioning(String serviceRole, Duration minOutboxRetention, Duration gapTimeoutFloor,
            List<String> targetSchemas) {
        String svc = SqlIdentifiers.require("serviceRole", serviceRole);
        String m = roleOf(svc);
        String allowlist = m + "." + MaintenanceRole.TARGET_SCHEMAS;
        StringBuilder listed = new StringBuilder();
        for (String schema : targetSchemas) {
            listed.append("INSERT INTO ").append(allowlist).append(" (schema_name) VALUES ('")
                    .append(SqlIdentifiers.require("targetSchema", schema)).append("') ON CONFLICT DO NOTHING;\n");
        }
        String minRetention = interval(minOutboxRetention);
        return String.join("\n",
                "DO $smss$ BEGIN",
                "  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '" + m + "') THEN",
                "    CREATE ROLE " + m + " NOLOGIN;",
                "  END IF;",
                "END $smss$;",
                "ALTER ROLE " + m + " NOLOGIN NOSUPERUSER NOBYPASSRLS NOCREATEDB NOCREATEROLE NOREPLICATION NOINHERIT;",
                "CREATE SCHEMA IF NOT EXISTS " + m + " AUTHORIZATION " + m + ";",
                "REVOKE ALL ON SCHEMA " + m + " FROM PUBLIC;",
                "GRANT USAGE ON SCHEMA " + m + " TO " + svc + ";",
                "CREATE TABLE IF NOT EXISTS " + allowlist + " (schema_name name PRIMARY KEY);",
                "ALTER TABLE " + allowlist + " OWNER TO " + m + ";",
                "REVOKE ALL ON TABLE " + allowlist + " FROM PUBLIC;",
                listed.toString(),
                function(m, svc, MaintenanceRole.REGISTER_TARGET_SCHEMA, "", "", "void", "",
                        "  IF NOT EXISTS (SELECT FROM pg_namespace n JOIN pg_roles r ON r.oid = n.nspowner"
                                + " WHERE n.nspname = target_schema AND r.rolname = '" + svc + "') THEN\n"
                                + "    RAISE EXCEPTION 'schema % is not owned by " + svc + "', target_schema"
                                + " USING ERRCODE = '42501';\n  END IF;\n"
                                + "  INSERT INTO " + allowlist + " (schema_name) VALUES (target_schema) ON CONFLICT DO NOTHING;\n"),
                function(m, svc, MaintenanceRole.OUTBOX_PURGE, "cutoff timestamptz, max_rows integer", "timestamptz, integer", "integer",
                        "n integer;",
                        schemaGuard(m) + CUTOFF_GUARD + MAX_ROWS_GUARD
                                + "  IF cutoff > now() - " + minRetention + " THEN\n"
                                + "    RAISE EXCEPTION 'cutoff % is inside the minimum outbox retention %', cutoff, "
                                + minRetention + " USING ERRCODE = '22023';\n  END IF;\n"
                                + "  EXECUTE format('DELETE FROM %I.outbox WHERE id IN (SELECT id FROM %I.outbox"
                                + " WHERE occurred_at < $1 ORDER BY occurred_at LIMIT $2)', target_schema, target_schema)"
                                + " USING cutoff, max_rows;\n"
                                + "  GET DIAGNOSTICS n = ROW_COUNT;\n  RETURN n;\n"),
                function(m, svc, MaintenanceRole.IDEMPOTENCY_PURGE, "cutoff timestamptz, max_rows integer", "timestamptz, integer", "integer",
                        "n integer;",
                        schemaGuard(m) + CUTOFF_GUARD + MAX_ROWS_GUARD
                                + "  EXECUTE format('DELETE FROM %I.idempotency_key WHERE (mfi_id, idempotency_key) IN"
                                + " (SELECT mfi_id, idempotency_key FROM %I.idempotency_key WHERE expires_at <= $1"
                                + " ORDER BY expires_at LIMIT $2)', target_schema, target_schema)"
                                + " USING least(cutoff, now()), max_rows;\n"
                                + "  GET DIAGNOSTICS n = ROW_COUNT;\n  RETURN n;\n"),
                function(m, svc, MaintenanceRole.INBOX_EXPIRED_GAPS, "cutoff timestamptz", "timestamptz",
                        "TABLE (mfi_id uuid, consumer text, event_id uuid)", "",
                        schemaGuard(m) + CUTOFF_GUARD
                                + "  RETURN QUERY EXECUTE format('SELECT p.mfi_id, p.consumer, p.event_id FROM %I.inbox_parked p"
                                + " WHERE p.exception_id IS NULL AND p.parked_at < $1 ORDER BY p.parked_at LIMIT $2', target_schema)"
                                + " USING least(cutoff, now() - " + interval(gapTimeoutFloor) + "), "
                                + MaintenanceRole.MAX_ROWS_CEILING + ";\n"));
    }

    /**
     * Owner-side SQL for {@code schema.table}: grants {@code privileges} to the maintenance role of the
     * role running the migration and (re)creates {@code maintenance_<command>} policies {@code TO}
     * that role only, one per command. {@code dropPolicies} are older policies to remove. Fails when
     * the maintenance role was not provisioned.
     */
    public static String tableAccess(String schema, String table, List<String> commands, List<String> dropPolicies) {
        String s = SqlIdentifiers.require("schema", schema);
        String t = SqlIdentifiers.require("table", table);
        StringBuilder sql = new StringBuilder();
        for (String old : dropPolicies) {
            sql.append("DROP POLICY IF EXISTS ").append(SqlIdentifiers.require("policy", old))
                    .append(" ON ").append(s).append('.').append(t).append(";\n");
        }
        sql.append("DO $smss$\nDECLARE m name := current_user || '").append(MaintenanceRole.ROLE_SUFFIX).append("';\nBEGIN\n")
                .append("  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = m) THEN\n")
                .append("    RAISE EXCEPTION 'maintenance role % does not exist: run MaintenanceRole.provisioningSql(%) as")
                .append(" a superuser first', m, current_user;\n  END IF;\n")
                .append("  EXECUTE format('GRANT USAGE ON SCHEMA %I TO %I', '").append(s).append("', m);\n")
                .append("  EXECUTE format('SELECT %I.").append(MaintenanceRole.REGISTER_TARGET_SCHEMA).append("(%L)', m, '")
                .append(s).append("');\n")
                .append("  EXECUTE format('GRANT ").append(String.join(", ", commands)).append(" ON %I.%I TO %I', '")
                .append(s).append("', '").append(t).append("', m);\n");
        for (String command : commands) {
            String policy = MaintenanceRole.POLICY_PREFIX + command.toLowerCase(java.util.Locale.ROOT);
            sql.append("  EXECUTE format('DROP POLICY IF EXISTS %I ON %I.%I', '").append(policy).append("', '")
                    .append(s).append("', '").append(t).append("');\n")
                    .append("  EXECUTE format('CREATE POLICY %I ON %I.%I FOR ").append(command)
                    .append(" TO %I USING (true)', '").append(policy).append("', '").append(s).append("', '")
                    .append(t).append("', m);\n");
        }
        return sql.append("END $smss$;").toString();
    }

    /** {@code SELECT * FROM maint.function(current_schema(), ...)} for the connection's user. */
    static String call(Connection c, String function, int argCount) throws SQLException {
        String user;
        try (PreparedStatement ps = c.prepareStatement("SELECT current_user"); ResultSet rs = ps.executeQuery()) {
            rs.next();
            user = rs.getString(1);
        }
        return "SELECT * FROM " + roleOf(user) + "." + SqlIdentifiers.require("function", function)
                + "(current_schema()::name" + ", ?".repeat(argCount) + ")";
    }

    /**
     * Calls the purge {@code function(target_schema, cutoff, batchSize)} in every placement until a
     * batch deletes fewer than {@code batchSize} rows (one transaction per batch); returns the total.
     */
    public static long purgeEveryPlacement(DataSource dataSource, String function, Instant cutoff, int batchSize) {
        OffsetDateTime at = OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC);
        long total = 0;
        for (long n : onEveryPlacement(dataSource, function, 2, (c, sql) -> {
            long deleted = 0;
            int batch;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setObject(1, at);
                ps.setInt(2, batchSize);
                do {
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        batch = rs.getInt(1);
                    }
                    deleted += batch;
                } while (batch == batchSize);
            }
            return deleted;
        })) {
            total += n;
        }
        return total;
    }

    /** Work on one connection of one placement. */
    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection, String callSql) throws SQLException;
    }

    /**
     * Runs {@code work} once per placement of {@code dataSource} (shared pool, every level-2 schema and
     * level-3 database its tenant directory lists), each on a tenantless connection in autocommit,
     * handing it the call SQL of {@code function}. Returns the results in placement order.
     */
    public static <T> List<T> onEveryPlacement(DataSource dataSource, String function, int argCount, Work<T> work) {
        List<T> out = new ArrayList<>();
        for (DataSource target : TenantScopedDataSource.placements(dataSource)) {
            try (Connection c = target.getConnection()) {
                boolean autoCommit = c.getAutoCommit();
                c.setAutoCommit(true); // one transaction per call, committed before the next batch
                try {
                    out.add(work.run(c, call(c, function, argCount)));
                } finally {
                    c.setAutoCommit(autoCommit);
                }
            } catch (SQLException e) {
                throw new IllegalStateException(function + " failed: " + e.getMessage(), e);
            }
        }
        return out;
    }
}
