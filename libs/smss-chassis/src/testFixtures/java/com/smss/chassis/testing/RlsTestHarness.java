package com.smss.chassis.testing;

import com.smss.chassis.tenant.GlobalTableRegistry;
import com.smss.chassis.tenant.MaintenanceRole;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * RLS test harness (FR-PLT-011/012, SHARED-CORE §21.4, §24.3): real PostgreSQL with RLS on, roles set
 * up like the Compose database (one non-superuser role per service owning its schema, no BYPASSRLS),
 * and assertions every service runs for each of its tables.
 *
 * <pre>{@code
 * RlsTestHarness pg = RlsTestHarness.shared();          // one postgres:18-alpine per test JVM
 * String role = pg.createServiceSchema("loan_servicing");
 * // run the service's Flyway migrations as `role` against pg.serviceDataSource(role)
 * pg.assertSchemaCompliant("loan_servicing", GlobalTableRegistry.fromClasspath());
 * pg.assertIsolated(role, "loan_servicing.loan", "INSERT INTO loan_servicing.loan (id, mfi_id) VALUES (gen_random_uuid(), ?)");
 * }</pre>
 *
 * <p>Consume as {@code testImplementation(testFixtures("com.smss:smss-chassis:<version>"))}.
 */
public final class RlsTestHarness {

    /** Image used by {@link #shared()}; matches the Compose database. */
    public static final String IMAGE = "postgres:18-alpine";

    /** Password of every role {@link #createServiceSchema} creates. Test-only. */
    public static final String SERVICE_PASSWORD = "smss-test";

    /** Infrastructure tables that hold no MFI data and are not checked by {@link #assertSchemaCompliant}. */
    public static final Set<String> INFRASTRUCTURE_TABLES = Set.of("flyway_schema_history");

    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    private static RlsTestHarness shared;

    private final String serverUrl;
    private final String database;
    private final String adminUser;
    private final String adminPassword;

    private RlsTestHarness(String jdbcUrl, String adminUser, String adminPassword) {
        int slash = jdbcUrl.lastIndexOf('/');
        int query = jdbcUrl.indexOf('?', slash);
        this.serverUrl = jdbcUrl.substring(0, slash + 1);
        this.database = jdbcUrl.substring(slash + 1, query < 0 ? jdbcUrl.length() : query);
        this.adminUser = adminUser;
        this.adminPassword = adminPassword;
    }

    /** A harness on one {@value #IMAGE} container shared by every test in this JVM, started on first use. */
    public static synchronized RlsTestHarness shared() {
        if (shared == null) {
            PostgreSQLContainer container = new PostgreSQLContainer(IMAGE).withDatabaseName("smss");
            container.start();
            shared = new RlsTestHarness(container.getJdbcUrl(), container.getUsername(), container.getPassword());
        }
        return shared;
    }

    /** A harness on an existing PostgreSQL, given a superuser connection. */
    public static RlsTestHarness connect(String jdbcUrl, String adminUser, String adminPassword) {
        return new RlsTestHarness(jdbcUrl, adminUser, adminPassword);
    }

    /** The superuser role (setup only; never the role a service runs as). */
    public String adminRole() {
        return adminUser;
    }

    /** The default database name. */
    public String database() {
        return database;
    }

    /** Superuser connections to the default database. */
    public DataSource adminDataSource() {
        return dataSource(adminUser, adminPassword, database);
    }

    /**
     * Creates a service role and its schema like the Compose init script: role {@code schema}, LOGIN,
     * no SUPERUSER, no BYPASSRLS, owning schema {@code schema}, {@code search_path = schema}; then
     * provisions its {@link MaintenanceRole} as the superuser. Returns the role name.
     */
    public String createServiceSchema(String schema) {
        String s = identifier(schema);
        run(adminUser, database, "CREATE ROLE " + s + " LOGIN NOSUPERUSER NOBYPASSRLS PASSWORD '" + SERVICE_PASSWORD + "';"
                + "CREATE SCHEMA " + s + " AUTHORIZATION " + s + ";"
                + "ALTER ROLE " + s + " SET search_path = " + s + ";");
        run(adminUser, database, MaintenanceRole.provisioningSql(s));
        return s;
    }

    /** Creates an extra schema (tenancy level 2) owned by {@code serviceRole}. */
    public void createTenantSchema(String serviceRole, String schema) {
        run(adminUser, database, "CREATE SCHEMA " + identifier(schema) + " AUTHORIZATION " + identifier(serviceRole) + ";");
    }

    /**
     * Creates a dedicated database (tenancy level 3) in which {@code serviceRole} owns a schema of the
     * same name, so the service's unqualified SQL runs unchanged.
     */
    public void createDedicatedDatabase(String newDatabase, String serviceRole) {
        String db = identifier(newDatabase);
        String r = identifier(serviceRole);
        run(adminUser, database, "CREATE DATABASE " + db);
        run(adminUser, db, "REVOKE ALL ON SCHEMA public FROM PUBLIC; CREATE SCHEMA " + r + " AUTHORIZATION " + r + ";");
        run(adminUser, db, MaintenanceRole.provisioningSql(r));
    }

    /** Connections as {@code role} to the default database, without tenant scoping. */
    public DataSource serviceDataSource(String role) {
        return serviceDataSource(role, database);
    }

    /** Connections as {@code role} to {@code db}, without tenant scoping. */
    public DataSource serviceDataSource(String role, String db) {
        return dataSource(identifier(role), role.equals(adminUser) ? adminPassword : SERVICE_PASSWORD, identifier(db));
    }

    /** Runs {@code sql} (one or more statements) as {@code role} in the default database. */
    public void execute(String role, String sql) {
        run(role, database, sql);
    }

    /** Runs {@code sql} as {@code role} in {@code db}. */
    public void execute(String role, String db, String sql) {
        run(role, db, sql);
    }

    /** FR-PLT-011: fails when {@code role} is a superuser or has BYPASSRLS. */
    public void assertNoBypassRls(String role) {
        try (Connection c = adminDataSource().getConnection();
                PreparedStatement ps = c.prepareStatement("SELECT rolsuper, rolbypassrls FROM pg_roles WHERE rolname = ?")) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new AssertionError("role " + role + " does not exist");
                }
                if (rs.getBoolean(1) || rs.getBoolean(2)) {
                    throw new AssertionError("role " + role + " is SUPERUSER or has BYPASSRLS: RLS would not apply (FR-PLT-011)");
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * FR-PLT-011: fails unless the {@link MaintenanceRole} of {@code serviceRole} is sealed: it exists,
     * cannot log in, is neither SUPERUSER nor BYPASSRLS, and no role is a member of it, so no session
     * can {@code SET ROLE} to it and use the policies granted to it.
     */
    public void assertMaintenanceRoleSealed(String serviceRole) {
        String problem = maintenanceRoleProblem(MaintenanceRole.roleName(identifier(serviceRole)));
        if (problem != null) {
            throw new AssertionError(problem);
        }
    }

    private String maintenanceRoleProblem(String role) {
        try (Connection c = adminDataSource().getConnection();
                PreparedStatement ps = c.prepareStatement("""
                        SELECT r.rolcanlogin, r.rolsuper, r.rolbypassrls,
                               (SELECT count(*) FROM pg_auth_members m WHERE m.roleid = r.oid)
                        FROM pg_roles r WHERE r.rolname = ?""")) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return "maintenance role " + role + " does not exist";
                }
                if (rs.getBoolean(1) || rs.getBoolean(2) || rs.getBoolean(3)) {
                    return "maintenance role " + role + " can log in or is SUPERUSER/BYPASSRLS";
                }
                if (rs.getLong(4) != 0) {
                    return "maintenance role " + role + " has members who could SET ROLE to it";
                }
                return null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * FR-PLT-011: fails unless {@code schema.table} has {@code mfi_id uuid NOT NULL}, row level
     * security enabled and forced, a policy on {@code app.mfi_id} for every command, and no policy
     * that ignores the tenant setting, except policies {@code TO} a sealed {@link MaintenanceRole} only.
     */
    public void assertTenantScoped(String schema, String table) {
        List<String> problems = tenantProblems(schema, table);
        if (!problems.isEmpty()) {
            throw new AssertionError(schema + "." + table + " is not tenant-scoped: " + String.join("; ", problems));
        }
    }

    /**
     * Decision proposal G1 build-time check: every table in {@code schema} is either tenant-scoped
     * (see {@link #assertTenantScoped}) or listed in {@code registry} as platform-wide, in which case
     * it has no mfi_id but still has row level security enabled, forced and at least one policy.
     * {@link #INFRASTRUCTURE_TABLES} are skipped.
     */
    public void assertSchemaCompliant(String schema, GlobalTableRegistry registry) {
        List<String> problems = new ArrayList<>();
        for (String table : tables(schema)) {
            if (INFRASTRUCTURE_TABLES.contains(table)) {
                continue;
            }
            List<String> p = registry.contains(schema, table) ? globalProblems(schema, table) : tenantProblems(schema, table);
            if (!p.isEmpty()) {
                problems.add(schema + "." + table + (registry.contains(schema, table) ? " (registered global): " : ": ")
                        + String.join(", ", p));
            }
        }
        if (!problems.isEmpty()) {
            throw new AssertionError("tables neither tenant-scoped nor valid registered global tables:\n  "
                    + String.join("\n  ", problems));
        }
    }

    /**
     * FR-PLT-011/012 behavioural check on real data, run as the service role through
     * {@link TenantDataSource}: rows written for MFI A and MFI B with {@code insertSql} (one {@code ?}
     * placeholder, bound to the mfi_id); then A sees only A's rows, a query without tenant sees none,
     * and A cannot write a row for B.
     */
    public void assertIsolated(String role, String qualifiedTable, String insertSql) {
        String[] parts = qualifiedTable.split("\\.", 2);
        String table = identifier(parts[0]) + (parts.length == 2 ? "." + identifier(parts[1]) : "");
        DataSource ds = TenantDataSource.wrap(serviceDataSource(role));
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        TenantContext.runAs(a, () -> update(ds, insertSql, a));
        TenantContext.runAs(b, () -> update(ds, insertSql, b));
        String countAll = "SELECT count(*) FROM " + table;
        String countOther = countAll + " WHERE mfi_id <> ?";
        long seenByA = TenantContext.callAs(a, () -> count(ds, countAll, null));
        long otherSeenByA = TenantContext.callAs(a, () -> count(ds, countOther, a));
        long seenWithoutTenant = count(ds, countAll, null);
        if (seenByA < 1) {
            throw new AssertionError(table + ": MFI A cannot read its own row");
        }
        if (otherSeenByA != 0) {
            throw new AssertionError(table + ": MFI A sees " + otherSeenByA + " rows of other MFIs");
        }
        if (seenWithoutTenant != 0) {
            throw new AssertionError(table + ": a query without tenant sees " + seenWithoutTenant + " rows (FR-PLT-012)");
        }
        boolean crossWriteRefused;
        try {
            TenantContext.runAs(a, () -> update(ds, insertSql, b));
            crossWriteRefused = false;
        } catch (IllegalStateException e) {
            crossWriteRefused = true;
        }
        if (!crossWriteRefused) {
            throw new AssertionError(table + ": MFI A could write a row for MFI B");
        }
    }

    private List<String> tenantProblems(String schema, String table) {
        List<String> problems = new ArrayList<>();
        try (Connection c = adminDataSource().getConnection()) {
            Boolean[] rls = rlsFlags(c, schema, table);
            if (rls == null) {
                return List.of("table does not exist");
            }
            try (PreparedStatement ps = c.prepareStatement("""
                    SELECT a.attnotnull, a.atttypid = 'uuid'::regtype FROM pg_attribute a
                    JOIN pg_class t ON t.oid = a.attrelid JOIN pg_namespace n ON n.oid = t.relnamespace
                    WHERE n.nspname = ? AND t.relname = ? AND a.attname = 'mfi_id' AND NOT a.attisdropped""")) {
                ps.setString(1, schema);
                ps.setString(2, table);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        problems.add("no mfi_id column");
                    } else {
                        if (!rs.getBoolean(1)) {
                            problems.add("mfi_id is nullable");
                        }
                        if (!rs.getBoolean(2)) {
                            problems.add("mfi_id is not uuid");
                        }
                    }
                }
            }
            if (!rls[0]) {
                problems.add("row level security not enabled");
            }
            if (!rls[1]) {
                problems.add("FORCE ROW LEVEL SECURITY missing");
            }
            boolean tenantPolicy = false;
            for (String[] policy : policies(c, schema, table)) {
                boolean usesTenant = mentionsTenant(policy[1]) && (policy[2] == null || mentionsTenant(policy[2]));
                if (usesTenant && "ALL".equals(policy[0]) && policy[3].equals("PERMISSIVE")) {
                    tenantPolicy = true;
                } else if (!usesTenant && policy[3].equals("PERMISSIVE")) {
                    String role = policy[5];
                    if (role == null || !role.endsWith(MaintenanceRole.ROLE_SUFFIX)) {
                        problems.add("policy " + policy[4] + " ignores " + TenantDataSource.TENANT_SETTING);
                    } else {
                        String sealed = maintenanceRoleProblem(role);
                        if (sealed != null) {
                            problems.add("policy " + policy[4] + ": " + sealed);
                        }
                    }
                }
            }
            if (!tenantPolicy) {
                problems.add("no RLS policy on " + TenantDataSource.TENANT_SETTING);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return problems;
    }

    private List<String> globalProblems(String schema, String table) {
        List<String> problems = new ArrayList<>();
        try (Connection c = adminDataSource().getConnection()) {
            Boolean[] rls = rlsFlags(c, schema, table);
            try (PreparedStatement ps = c.prepareStatement("""
                    SELECT 1 FROM pg_attribute a JOIN pg_class t ON t.oid = a.attrelid
                    JOIN pg_namespace n ON n.oid = t.relnamespace
                    WHERE n.nspname = ? AND t.relname = ? AND a.attname = 'mfi_id' AND NOT a.attisdropped""")) {
                ps.setString(1, schema);
                ps.setString(2, table);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        problems.add("a platform-wide table has no mfi_id");
                    }
                }
            }
            if (!rls[0] || !rls[1]) {
                problems.add("row level security not enabled and forced");
            }
            if (policies(c, schema, table).isEmpty()) {
                problems.add("no RLS policy");
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return problems;
    }

    private static boolean mentionsTenant(String expression) {
        return expression != null && expression.contains(TenantDataSource.TENANT_SETTING) && expression.contains("mfi_id");
    }

    private static Boolean[] rlsFlags(Connection c, String schema, String table) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT t.relrowsecurity, t.relforcerowsecurity FROM pg_class t
                JOIN pg_namespace n ON n.oid = t.relnamespace WHERE n.nspname = ? AND t.relname = ? AND t.relkind IN ('r', 'p')""")) {
            ps.setString(1, schema);
            ps.setString(2, table);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Boolean[] {rs.getBoolean(1), rs.getBoolean(2)} : null;
            }
        }
    }

    /** cmd, qual, with_check, permissive, name, the only role (null unless exactly one non-public role). */
    private static List<String[]> policies(Connection c, String schema, String table) throws SQLException {
        List<String[]> out = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT cmd, qual, with_check, permissive, policyname,"
                        + " CASE WHEN cardinality(roles) = 1 AND roles[1] <> 'public' THEN roles[1] END"
                        + " FROM pg_policies WHERE schemaname = ? AND tablename = ?")) {
            ps.setString(1, schema);
            ps.setString(2, table);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new String[] {rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                            rs.getString(6)});
                }
            }
        }
        return out;
    }

    private List<String> tables(String schema) {
        List<String> out = new ArrayList<>();
        try (Connection c = adminDataSource().getConnection();
                PreparedStatement ps = c.prepareStatement("""
                        SELECT t.relname FROM pg_class t JOIN pg_namespace n ON n.oid = t.relnamespace
                        WHERE n.nspname = ? AND t.relkind IN ('r', 'p') AND NOT t.relispartition ORDER BY 1""")) {
            ps.setString(1, schema);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private static void update(DataSource ds, String sql, UUID mfiId) {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, mfiId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private static long count(DataSource ds, String sql, UUID param) {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (param != null) {
                ps.setObject(1, param);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private void run(String role, String db, String sql) {
        try (Connection c = serviceDataSource(role, db).getConnection(); Statement st = c.createStatement()) {
            st.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private DataSource dataSource(String user, String password, String db) {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(serverUrl + db);
        ds.setUser(user);
        ds.setPassword(password);
        return ds;
    }

    private static String identifier(String value) {
        if (value == null || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException("not a lower-case PostgreSQL identifier: " + value);
        }
        return value;
    }
}
