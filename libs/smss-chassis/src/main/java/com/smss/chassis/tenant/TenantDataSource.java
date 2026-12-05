package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.internal.TenantScopedDataSource;
import java.util.Objects;
import java.util.function.Function;
import javax.sql.DataSource;

/**
 * Tenant-scoped connections for JPA and JdbcTemplate alike (FR-PLT-010/011, D-28): every connection
 * handed out has {@value #TENANT_SETTING} set from {@link TenantContext} before the first statement
 * and cleared when it goes back to the pool.
 *
 * <p>Register the wrapped pool as the service's only {@code DataSource} bean; Hibernate and
 * {@code JdbcTemplate} then both draw tenant-scoped connections. Without a tenant the setting is
 * empty, so every RLS-protected query returns zero rows (FR-PLT-012).
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public final class TenantDataSource {

    /** PostgreSQL setting the RLS policies read: {@code mfi_id = current_setting('app.mfi_id')::uuid}. */
    public static final String TENANT_SETTING = "app.mfi_id";

    /** Name of the policy {@link #rlsMigrationSql} creates on every tenant-scoped table. */
    public static final String TENANT_POLICY = "tenant_isolation";

    /**
     * The RLS predicate. An unset or empty setting compares with NULL, so a query without a tenant
     * returns zero rows instead of failing on a uuid cast (FR-PLT-012).
     */
    public static final String TENANT_PREDICATE =
            "mfi_id = nullif(current_setting('" + TENANT_SETTING + "', true), '')::uuid";

    private TenantDataSource() {
    }

    /** Wraps the service's pool so every connection is tenant-scoped (every MFI at tenancy level 1). */
    public static DataSource wrap(DataSource target) {
        Objects.requireNonNull(target, "target");
        return TenantScopedDataSource.create(target, null, null);
    }

    /**
     * Wraps the service's pool for all three tenancy levels (FR-PLT-010): the tenant's placement is
     * read from {@code directory} (pass a {@link TenantDirectory#cached cached} one); level 2 sets the
     * MFI's own schema as {@code search_path}; level 3 draws the connection from
     * {@code dedicatedDatabases.apply(placement.database())}, a pool the service keeps per database.
     * Service code stays the same at every level.
     */
    public static DataSource wrap(DataSource shared, TenantDirectory directory,
            Function<String, DataSource> dedicatedDatabases) {
        Objects.requireNonNull(shared, "shared");
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(dedicatedDatabases, "dedicatedDatabases");
        return TenantScopedDataSource.create(shared, directory, dedicatedDatabases);
    }

    /**
     * SQL that makes {@code schema.table} tenant-scoped (FR-PLT-011), for a Flyway migration: adds
     * {@code mfi_id uuid NOT NULL} (keeping an existing column), enables and forces row level
     * security, and (re)creates the {@value #TENANT_POLICY} policy on {@value #TENANT_SETTING}.
     * Repeatable. FORCE matters: each service role owns its tables, and owners skip RLS without it.
     */
    public static String rlsMigrationSql(String schema, String table) {
        String t = qualified(schema, table);
        return String.join("\n",
                "ALTER TABLE " + t + " ADD COLUMN IF NOT EXISTS mfi_id uuid;",
                "ALTER TABLE " + t + " ALTER COLUMN mfi_id SET NOT NULL;",
                "ALTER TABLE " + t + " ENABLE ROW LEVEL SECURITY;",
                "ALTER TABLE " + t + " FORCE ROW LEVEL SECURITY;",
                "DROP POLICY IF EXISTS " + TENANT_POLICY + " ON " + t + ";",
                "CREATE POLICY " + TENANT_POLICY + " ON " + t + " USING (" + TENANT_PREDICATE + ") WITH CHECK ("
                        + TENANT_PREDICATE + ");");
    }

    /**
     * SQL for a platform-wide table listed in the {@link GlobalTableRegistry} (decision proposal G1):
     * no mfi_id; row level security enabled and forced; every role may read; only
     * {@code writerRole} (the owning service's platform role, which must exist) may write. Repeatable.
     */
    public static String globalTableMigrationSql(String schema, String table, String writerRole) {
        String t = qualified(schema, table);
        String writer = SqlIdentifiers.require("writerRole", writerRole);
        return String.join("\n",
                "ALTER TABLE " + t + " ENABLE ROW LEVEL SECURITY;",
                "ALTER TABLE " + t + " FORCE ROW LEVEL SECURITY;",
                "DROP POLICY IF EXISTS global_read ON " + t + ";",
                "DROP POLICY IF EXISTS global_write ON " + t + ";",
                "CREATE POLICY global_read ON " + t + " FOR SELECT USING (true);",
                "CREATE POLICY global_write ON " + t + " FOR ALL TO " + writer + " USING (true) WITH CHECK (true);");
    }

    private static String qualified(String schema, String table) {
        return SqlIdentifiers.require("schema", schema) + "." + SqlIdentifiers.require("table", table);
    }
}
