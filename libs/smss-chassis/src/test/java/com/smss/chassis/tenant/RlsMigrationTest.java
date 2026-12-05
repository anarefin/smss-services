package com.smss.chassis.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.testing.RlsTestHarness;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * FR-PLT-011 (SHARED-CORE §5.2): every table holding MFI data has mfi_id NOT NULL, an RLS policy on
 * app.mfi_id and FORCE ROW LEVEL SECURITY; service roles have no BYPASSRLS. Real PostgreSQL.
 */
class RlsMigrationTest {

    private static RlsTestHarness pg;
    private static String role;

    @BeforeAll
    static void startPostgres() {
        pg = RlsTestHarness.shared();
        role = pg.createServiceSchema("mig_svc");
    }

    @Test
    void FR_PLT_011_migrationHelperCreatesMfiIdNotNullPolicyAndForceRls() {
        pg.execute(role, "CREATE TABLE mig_svc.loan (id uuid PRIMARY KEY, amount numeric(18,2))");
        pg.execute(role, TenantDataSource.rlsMigrationSql("mig_svc", "loan"));

        JdbcTemplate admin = new JdbcTemplate(pg.adminDataSource());
        assertEquals(Boolean.TRUE, admin.queryForObject("""
                SELECT a.attnotnull FROM pg_attribute a JOIN pg_class c ON c.oid = a.attrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'mig_svc' AND c.relname = 'loan' AND a.attname = 'mfi_id'
                  AND a.atttypid = 'uuid'::regtype""", Boolean.class));
        Map<String, Object> rls = admin.queryForMap("""
                SELECT c.relrowsecurity, c.relforcerowsecurity FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 'mig_svc' AND c.relname = 'loan'""");
        assertEquals(Boolean.TRUE, rls.get("relrowsecurity"));
        assertEquals(Boolean.TRUE, rls.get("relforcerowsecurity"));
        String using = admin.queryForObject(
                "SELECT qual FROM pg_policies WHERE schemaname = 'mig_svc' AND tablename = 'loan'", String.class);
        assertTrue(using.contains("app.mfi_id") && using.contains("mfi_id"), using);

        pg.assertTenantScoped("mig_svc", "loan");
    }

    @Test
    void FR_PLT_011_migrationHelperIsRepeatableAndKeepsExistingMfiIdColumn() {
        pg.execute(role, "CREATE TABLE mig_svc.branch (id uuid PRIMARY KEY, mfi_id uuid NOT NULL)");
        pg.execute(role, TenantDataSource.rlsMigrationSql("mig_svc", "branch"));
        pg.execute(role, TenantDataSource.rlsMigrationSql("mig_svc", "branch"));
        pg.assertTenantScoped("mig_svc", "branch");
    }

    @Test
    void FR_PLT_011_serviceRoleHasNoBypassRls() {
        JdbcTemplate admin = new JdbcTemplate(pg.adminDataSource());
        assertFalse(admin.queryForObject("SELECT rolbypassrls OR rolsuper FROM pg_roles WHERE rolname = ?",
                Boolean.class, role));
        pg.assertNoBypassRls(role);

        pg.execute(pg.adminRole(), "CREATE ROLE mig_bypass LOGIN BYPASSRLS");
        AssertionError e = assertThrows(AssertionError.class, () -> pg.assertNoBypassRls("mig_bypass"));
        assertTrue(e.getMessage().contains("BYPASSRLS"), e.getMessage());
    }

    @Test
    void FR_PLT_011_harnessFailsForTableWithoutPolicy() {
        pg.execute(role, "CREATE TABLE mig_svc.no_policy (id uuid PRIMARY KEY, mfi_id uuid NOT NULL)");
        AssertionError e = assertThrows(AssertionError.class, () -> pg.assertTenantScoped("mig_svc", "no_policy"));
        assertTrue(e.getMessage().contains("mig_svc.no_policy"), e.getMessage());

        pg.execute(role, "ALTER TABLE mig_svc.no_policy ENABLE ROW LEVEL SECURITY");
        assertThrows(AssertionError.class, () -> pg.assertTenantScoped("mig_svc", "no_policy"),
                "RLS without FORCE does not bind the owning service role");
    }

    @Test
    void FR_PLT_012_harnessProvesIsolationOnRealRowsAndFailsWithoutAPolicy() {
        pg.execute(role, "CREATE TABLE mig_svc.deposit (id uuid PRIMARY KEY DEFAULT gen_random_uuid(), amount numeric(18,2))");
        pg.execute(role, TenantDataSource.rlsMigrationSql("mig_svc", "deposit"));
        pg.assertIsolated(role, "mig_svc.deposit", "INSERT INTO mig_svc.deposit (mfi_id, amount) VALUES (?, 1000.00)");

        pg.execute(role, "CREATE TABLE mig_svc.open_table (id uuid PRIMARY KEY DEFAULT gen_random_uuid(), mfi_id uuid NOT NULL)");
        AssertionError e = assertThrows(AssertionError.class,
                () -> pg.assertIsolated(role, "mig_svc.open_table", "INSERT INTO mig_svc.open_table (mfi_id) VALUES (?)"));
        assertTrue(e.getMessage().contains("mig_svc.open_table"), e.getMessage());

        pg.execute(role, "CREATE TABLE mig_svc.leaky (id uuid PRIMARY KEY DEFAULT gen_random_uuid(), mfi_id uuid NOT NULL);"
                + TenantDataSource.rlsMigrationSql("mig_svc", "leaky")
                + "CREATE POLICY read_all ON mig_svc.leaky FOR SELECT USING (true);");
        assertThrows(AssertionError.class, () -> pg.assertTenantScoped("mig_svc", "leaky"));
        assertThrows(AssertionError.class,
                () -> pg.assertIsolated(role, "mig_svc.leaky", "INSERT INTO mig_svc.leaky (mfi_id) VALUES (?)"));

        pg.execute(role, "CREATE TABLE mig_svc.write_any (id uuid PRIMARY KEY DEFAULT gen_random_uuid(), mfi_id uuid NOT NULL);"
                + "ALTER TABLE mig_svc.write_any ENABLE ROW LEVEL SECURITY; ALTER TABLE mig_svc.write_any FORCE ROW LEVEL SECURITY;"
                + "CREATE POLICY t ON mig_svc.write_any USING (" + TenantDataSource.TENANT_PREDICATE + ") WITH CHECK (true);");
        AssertionError crossWrite = assertThrows(AssertionError.class,
                () -> pg.assertIsolated(role, "mig_svc.write_any", "INSERT INTO mig_svc.write_any (mfi_id) VALUES (?)"));
        assertTrue(crossWrite.getMessage().contains("write a row for MFI B"), crossWrite.getMessage());
    }

    @Test
    void FR_PLT_011_harnessFailsForNullableMfiIdOrMissingColumn() {
        pg.execute(role, "CREATE TABLE mig_svc.nullable (id uuid PRIMARY KEY, mfi_id uuid)");
        assertThrows(AssertionError.class, () -> pg.assertTenantScoped("mig_svc", "nullable"));
        assertThrows(AssertionError.class, () -> pg.assertTenantScoped("mig_svc", "does_not_exist"));
    }

    @Test
    void FR_PLT_011_migrationHelperRefusesUnsafeIdentifiers() {
        assertThrows(IllegalArgumentException.class, () -> TenantDataSource.rlsMigrationSql("svc", "x; DROP TABLE y"));
        assertThrows(IllegalArgumentException.class, () -> TenantDataSource.rlsMigrationSql("Svc", "loan"));
        assertThrows(IllegalArgumentException.class, () -> TenantDataSource.rlsMigrationSql(null, "loan"));
        assertThrows(IllegalArgumentException.class,
                () -> TenantDataSource.globalTableMigrationSql("svc", "region", "bad role"));
    }

    @Test
    void G1_buildTimeCheckFailsATableThatIsNeitherTenantScopedNorRegisteredGlobal() {
        String g1 = pg.createServiceSchema("g1_svc");
        pg.execute(g1, "CREATE TABLE g1_svc.loan (id uuid PRIMARY KEY)");
        pg.execute(g1, TenantDataSource.rlsMigrationSql("g1_svc", "loan"));
        pg.execute(g1, "CREATE TABLE g1_svc.region (code text PRIMARY KEY, name text NOT NULL)");
        pg.execute(g1, TenantDataSource.globalTableMigrationSql("g1_svc", "region", "g1_svc"));
        pg.execute(g1, "CREATE TABLE g1_svc.flyway_schema_history (installed_rank int PRIMARY KEY)");

        GlobalTableRegistry registry = GlobalTableRegistry.of("g1_svc.region");
        pg.assertSchemaCompliant("g1_svc", registry);

        AssertionError unregistered = assertThrows(AssertionError.class,
                () -> pg.assertSchemaCompliant("g1_svc", GlobalTableRegistry.of()));
        assertTrue(unregistered.getMessage().contains("g1_svc.region"), unregistered.getMessage());

        pg.execute(g1, "CREATE TABLE g1_svc.stray (id uuid PRIMARY KEY)");
        AssertionError stray = assertThrows(AssertionError.class, () -> pg.assertSchemaCompliant("g1_svc", registry));
        assertTrue(stray.getMessage().contains("g1_svc.stray"), stray.getMessage());
        pg.execute(g1, "DROP TABLE g1_svc.stray");

        pg.execute(g1, "CREATE TABLE g1_svc.global_no_rls (code text PRIMARY KEY)");
        assertThrows(AssertionError.class,
                () -> pg.assertSchemaCompliant("g1_svc", GlobalTableRegistry.of("g1_svc.region", "g1_svc.global_no_rls")),
                "a registered global table still needs RLS + FORCE");
        pg.execute(g1, "DROP TABLE g1_svc.global_no_rls");

        pg.execute(g1, "CREATE TABLE g1_svc.global_with_mfi (code text PRIMARY KEY, mfi_id uuid NOT NULL)");
        pg.execute(g1, TenantDataSource.globalTableMigrationSql("g1_svc", "global_with_mfi", "g1_svc"));
        assertThrows(AssertionError.class,
                () -> pg.assertSchemaCompliant("g1_svc", GlobalTableRegistry.of("g1_svc.region", "g1_svc.global_with_mfi")),
                "a global table holds no single MFI's data, so it has no mfi_id");
        pg.execute(g1, "DROP TABLE g1_svc.global_with_mfi");
    }

    @Test
    void G1_globalTableIsReadableByEveryTenantAndWritableOnlyByTheOwningRole() {
        String owner = pg.createServiceSchema("g1_ref");
        pg.execute(owner, "CREATE TABLE g1_ref.bank (code text PRIMARY KEY, name text NOT NULL)");
        pg.execute(pg.adminRole(), "CREATE ROLE g1_ref_platform LOGIN PASSWORD 'smss-test'");
        pg.execute(owner, TenantDataSource.globalTableMigrationSql("g1_ref", "bank", "g1_ref_platform"));
        pg.execute(owner, "GRANT USAGE ON SCHEMA g1_ref TO g1_ref_platform");
        pg.execute(owner, "GRANT SELECT, INSERT ON g1_ref.bank TO g1_ref_platform");

        pg.execute("g1_ref_platform", "INSERT INTO g1_ref.bank VALUES ('NMB', 'NMB Bank')");
        JdbcTemplate tenantA = new JdbcTemplate(TenantDataSource.wrap(pg.serviceDataSource(owner)));
        assertEquals(1, TenantContext.callAs(java.util.UUID.randomUUID(),
                () -> tenantA.queryForObject("SELECT count(*) FROM g1_ref.bank", Integer.class)));
        assertEquals(1, tenantA.queryForObject("SELECT count(*) FROM g1_ref.bank", Integer.class));
        assertThrows(Exception.class, () -> TenantContext.callAs(java.util.UUID.randomUUID(),
                () -> tenantA.update("INSERT INTO g1_ref.bank VALUES ('CRDB', 'CRDB Bank')")));
    }
}
