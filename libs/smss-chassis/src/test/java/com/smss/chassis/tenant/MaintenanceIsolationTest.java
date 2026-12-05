package com.smss.chassis.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.exceptions.ExceptionPublisher;
import com.smss.chassis.exceptions.ExceptionSeverity;
import com.smss.chassis.exceptions.ExceptionTables;
import com.smss.chassis.idempotency.IdempotencyRetentionJob;
import com.smss.chassis.idempotency.IdempotencyTables;
import com.smss.chassis.inbox.GapPolicy;
import com.smss.chassis.inbox.InboxTables;
import com.smss.chassis.inbox.OrderedInbox;
import com.smss.chassis.outbox.OutboxPublisher;
import com.smss.chassis.outbox.OutboxRetentionJob;
import com.smss.chassis.outbox.OutboxTables;
import com.smss.chassis.testing.RlsTestHarness;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import tools.jackson.databind.ObjectMapper;

/**
 * Review fixes (FR-PLT-010/011/012): the cross-tenant jobs (outbox and idempotency retention, inbox gap
 * sweep) no longer rely on RLS policies keyed on a session setting; they run through SECURITY DEFINER
 * functions of a sealed maintenance role, in every placement the tenant directory lists.
 */
class MaintenanceIsolationTest {

    private static final String SCHEMA = "mnt_svc";
    private static final String L2_SCHEMA = "mnt_svc_l2";
    private static final String L3_DATABASE = "mnt_mfi_d";
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-00000000a1aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-00000000a1bb");
    private static final UUID MFI_C = UUID.fromString("0192ab00-0000-7000-8000-00000000a1cc"); // level 2
    private static final UUID MFI_D = UUID.fromString("0192ab00-0000-7000-8000-00000000a1dd"); // level 3
    /** In the past of the database clock: the functions bound every cutoff by the database's now(). */
    private static final Instant NOW = Instant.now().minus(Duration.ofDays(3)).truncatedTo(ChronoUnit.SECONDS);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<String> OLD_SETTINGS =
            List.of("app.outbox_purge_before", "app.idempotency_purge_before", "app.inbox_gap_before");
    private static final AtomicReference<Instant> TIME = new AtomicReference<>(NOW);
    private static final SmssClock CLOCK = new SmssClock() {
        @Override
        public Instant now() {
            return TIME.get();
        }

        @Override
        public ZoneId zone() {
            return EAT;
        }
    };

    private static RlsTestHarness pg;
    private static String role;
    private static DataSource plain;
    private static DataSource placed;

    @BeforeAll
    static void schemas() {
        pg = RlsTestHarness.shared();
        role = pg.createServiceSchema(SCHEMA);
        pg.createTenantSchema(role, L2_SCHEMA);
        pg.createDedicatedDatabase(L3_DATABASE, role);
        for (String s : List.of(SCHEMA, L2_SCHEMA)) {
            pg.execute(role, migrations(s));
        }
        pg.execute(role, L3_DATABASE, migrations(role));
        plain = pg.serviceDataSource(role);
        DataSource l3 = pg.serviceDataSource(role, L3_DATABASE);
        TenantDirectory directory = new TenantDirectory() {
            @Override
            public Optional<TenantPlacement> lookup(UUID mfiId) {
                if (mfiId.equals(MFI_C)) {
                    return Optional.of(TenantPlacement.dedicatedSchema(MFI_C, L2_SCHEMA));
                }
                if (mfiId.equals(MFI_D)) {
                    return Optional.of(TenantPlacement.dedicatedDatabase(MFI_D, L3_DATABASE));
                }
                return Optional.of(TenantPlacement.pooled(mfiId));
            }

            @Override
            public Collection<TenantPlacement> placements() {
                return List.of(lookup(MFI_C).orElseThrow(), lookup(MFI_D).orElseThrow());
            }
        };
        placed = TenantDataSource.wrap(plain, TenantDirectory.cached(directory),
                db -> L3_DATABASE.equals(db) ? l3 : null);
    }

    private static String migrations(String schema) {
        return OutboxTables.migrationSql(schema) + ExceptionTables.migrationSql(schema)
                + InboxTables.migrationSql(schema) + InboxTables.orderingMigrationSql(schema)
                + IdempotencyTables.migrationSql(schema) + IdempotencyTables.migrationSql(schema); // repeatable
    }

    private static void insertOld(DataSource ds, UUID mfi, Instant at) {
        TenantContext.runAs(mfi, () -> {
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                String when = "'" + at + "'::timestamptz";
                st.execute("INSERT INTO outbox (id, mfi_id, aggregate_type, aggregate_id, aggregate_seq, event_type,"
                        + " event_version, source, occurred_at, payload) VALUES (gen_random_uuid(), '" + mfi
                        + "', 'loan', gen_random_uuid()::text, 1, 'loan.Created', 1, 'loan-servicing', " + when + ", '{}')");
                st.execute("INSERT INTO idempotency_key (mfi_id, idempotency_key, request_hash, created_at, expires_at)"
                        + " VALUES ('" + mfi + "', gen_random_uuid(), 'h', " + when + ", " + when + ")");
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static long countWithoutTenant(Connection c, String table) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT count(*) FROM " + table)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    // ---- 1: no setting-keyed policy; functions of a sealed maintenance role ----

    @Test
    void FR_PLT_012_aTenantlessSessionThatSetsTheOldSweepSettingsStillSeesZeroRows() throws SQLException {
        insertOld(TenantDataSource.wrap(plain), MFI_A, NOW.minus(Duration.ofDays(30)));
        try (Connection c = plain.getConnection(); Statement st = c.createStatement()) {
            c.setAutoCommit(false);
            for (String setting : OLD_SETTINGS) {
                st.execute("SELECT set_config('" + setting + "', 'infinity', true)");
            }
            st.execute("SELECT set_config('" + TenantDataSource.TENANT_SETTING + "', '', true)");
            for (String table : List.of("outbox", "idempotency_key", "inbox_parked", "outbox_aggregate_seq",
                    "inbox_aggregate_seq", "raised_exception")) {
                assertEquals(0, countWithoutTenant(c, table), table + " without tenant");
            }
            assertEquals(0, st.executeUpdate("DELETE FROM outbox"), "nothing deletable without tenant");
            assertEquals(0, st.executeUpdate("DELETE FROM idempotency_key"));
            c.rollback();
        }
        pg.assertSchemaCompliant(SCHEMA, GlobalTableRegistry.of());
        pg.assertSchemaCompliant(L2_SCHEMA, GlobalTableRegistry.of());
        try (Connection c = pg.adminDataSource().getConnection(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT count(*) FROM pg_policies WHERE schemaname IN ('" + SCHEMA
                        + "', '" + L2_SCHEMA + "') AND (qual LIKE '%purge_before%' OR qual LIKE '%gap_before%')")) {
            rs.next();
            assertEquals(0, rs.getLong(1), "no policy reads a sweep setting");
        }
    }

    @Test
    void FR_PLT_011_aTenantSessionCannotWidenNorBecomeTheMaintenanceRole() throws SQLException {
        DataSource ds = TenantDataSource.wrap(plain);
        insertOld(ds, MFI_A, NOW.minus(Duration.ofDays(30)));
        insertOld(ds, MFI_B, NOW.minus(Duration.ofDays(30)));
        pg.assertMaintenanceRoleSealed(role);
        String maint = MaintenanceRole.roleName(role);
        assertEquals("mnt_svc_maintenance", maint);
        TenantContext.runAs(MFI_A, () -> {
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                for (String setting : OLD_SETTINGS) {
                    st.execute("SELECT set_config('" + setting + "', 'infinity', false)");
                }
                for (String table : List.of("outbox", "idempotency_key")) {
                    try (ResultSet rs = st.executeQuery("SELECT count(*) FROM " + table + " WHERE mfi_id <> '" + MFI_A + "'")) {
                        rs.next();
                        assertEquals(0, rs.getLong(1), table + ": MFI A sees no other MFI's rows");
                    }
                }
                assertThrows(SQLException.class, () -> st.execute("SET ROLE " + maint));
                assertThrows(SQLException.class, () -> st.execute("SELECT " + maint + "." + MaintenanceRole.OUTBOX_PURGE
                        + "(current_schema()::name, 'infinity', 1000)"), "functions refuse a tenant session");
                assertThrows(SQLException.class, () -> st.execute("SELECT * FROM " + maint + "."
                        + MaintenanceRole.INBOX_EXPIRED_GAPS + "(current_schema()::name, 'infinity')"));
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        });
        // Another service's role may not execute the functions at all.
        String other = pg.createServiceSchema("mnt_other");
        assertThrows(IllegalStateException.class, () -> pg.execute(other, "SELECT " + maint + "."
                + MaintenanceRole.IDEMPOTENCY_PURGE + "('" + SCHEMA + "', 'infinity', 10)"));
        // ...nor reach this service's tables through its own functions.
        assertThrows(IllegalStateException.class, () -> pg.execute(other, "SELECT mnt_other_maintenance."
                + MaintenanceRole.OUTBOX_PURGE + "('" + SCHEMA + "', 'infinity', 10)"));
        assertThrows(IllegalArgumentException.class, () -> MaintenanceRole.provisioningSql("x; DROP TABLE y"));
    }

    @Test
    void FR_PLT_011_theMaintenanceFunctionsWorkWithoutTenantAndReturnOnlyWhatTheJobNeeds() throws SQLException {
        String schema = "mnt_fn";
        String fnRole = pg.createServiceSchema(schema);
        pg.execute(fnRole, migrations(schema));
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(fnRole));
        insertOld(ds, MFI_A, NOW.minus(Duration.ofDays(30)));
        insertOld(ds, MFI_B, NOW.minus(Duration.ofDays(30)));
        insertOld(ds, MFI_B, NOW);
        String m = MaintenanceRole.roleName(fnRole);
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery("SELECT " + m + ".outbox_purge(current_schema()::name, '" + NOW + "', 1000)")) {
                rs.next();
                assertEquals(2, rs.getInt(1), "old rows of both MFIs");
            }
            try (ResultSet rs = st.executeQuery("SELECT " + m + ".idempotency_purge(current_schema()::name, '" + NOW + "', 1)")) {
                rs.next();
                assertEquals(1, rs.getInt(1), "one batch");
            }
            try (ResultSet rs = st.executeQuery("SELECT * FROM " + m + ".inbox_expired_gaps(current_schema()::name, '" + NOW + "')")) {
                assertEquals(3, rs.getMetaData().getColumnCount(), "mfi_id, consumer, event_id only");
            }
            assertThrows(SQLException.class, () -> st.execute("SELECT " + m + ".outbox_purge(current_schema()::name, '" + NOW + "', 0)"));
        }
        assertEquals(1L, (long) TenantContext.callAs(MFI_B, () -> count(ds, "outbox")), "the recent row stays");
    }

    private static long count(DataSource ds, String table) {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT count(*) FROM " + table)) {
            rs.next();
            return rs.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void FR_PLT_011_theTableMigrationFailsWhenTheMaintenanceRoleWasNotProvisioned() {
        pg.execute(pg.adminRole(), "CREATE ROLE mnt_unprov LOGIN PASSWORD '" + RlsTestHarness.SERVICE_PASSWORD
                + "'; CREATE SCHEMA mnt_unprov AUTHORIZATION mnt_unprov;");
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> pg.execute("mnt_unprov", OutboxTables.migrationSql("mnt_unprov")));
        assertTrue(e.getMessage().contains("mnt_unprov_maintenance"), e.getMessage());
    }

    // ---- 1b: the functions bound their own work (min retention, schema allowlist, row ceiling) ----

    private static String bounded(String schema) {
        String r = pg.createServiceSchema(schema);
        pg.execute(r, migrations(schema));
        return r;
    }

    private static long scalar(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static long adminScalar(String sql) throws SQLException {
        try (Connection c = pg.adminDataSource().getConnection()) {
            return scalar(c, sql);
        }
    }

    @Test
    void FR_PLT_011_anOutboxCutoffInsideTheMinimumRetentionIsRejected() throws SQLException {
        String r = bounded("mnt_cut");
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(r));
        insertOld(ds, MFI_A, Instant.now().minus(Duration.ofHours(1)));
        insertOld(ds, MFI_B, Instant.now().minus(Duration.ofHours(1)));
        String m = MaintenanceRole.roleName(r);
        try (Connection c = ds.getConnection()) {
            for (String cutoff : List.of("'infinity'", "now()", "now() - interval '47 hours'")) {
                SQLException e = assertThrows(SQLException.class, () -> scalar(c, "SELECT " + m
                        + ".outbox_purge(current_schema()::name, " + cutoff + ", 1000)"), cutoff);
                assertTrue(e.getMessage().contains("minimum outbox retention"), e.getMessage());
            }
            assertEquals(0, scalar(c, "SELECT " + m + ".outbox_purge(current_schema()::name, now() - interval '49 hours', 1000)"));
        }
        for (UUID mfi : List.of(MFI_A, MFI_B)) {
            assertEquals(1L, (long) TenantContext.callAs(mfi, () -> count(ds, "outbox")), "undelivered rows survive");
        }
        assertEquals(Duration.ofHours(48), MaintenanceRole.DEFAULT_MIN_OUTBOX_RETENTION);
        assertTrue(MaintenanceRole.DEFAULT_MIN_OUTBOX_RETENTION.compareTo(MaintenanceRole.RELAY_RETRY_WINDOW) >= 0);
        assertThrows(IllegalArgumentException.class, () -> MaintenanceRole.provisioningSql("mnt_cut",
                MaintenanceRole.RELAY_RETRY_WINDOW.minusSeconds(1), MaintenanceRole.DEFAULT_GAP_TIMEOUT_FLOOR));
        assertThrows(IllegalArgumentException.class, () -> MaintenanceRole.provisioningSql("mnt_cut",
                MaintenanceRole.DEFAULT_MIN_OUTBOX_RETENTION, Duration.ZERO));
    }

    @Test
    void FR_PLT_011_theMinimumRetentionIsFixedAtProvisioning() throws SQLException {
        String r = bounded("mnt_minret");
        pg.execute(pg.adminRole(), MaintenanceRole.provisioningSql(r, Duration.ofDays(10), Duration.ofMinutes(2)));
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(r));
        String m = MaintenanceRole.roleName(r);
        try (Connection c = ds.getConnection()) {
            assertThrows(SQLException.class, () -> scalar(c, "SELECT " + m
                    + ".outbox_purge(current_schema()::name, now() - interval '9 days', 10)"));
            assertEquals(0, scalar(c, "SELECT " + m + ".outbox_purge(current_schema()::name, now() - interval '11 days', 10)"));
        }
        assertEquals(1, adminScalar("SELECT count(*) FROM " + m + "." + MaintenanceRole.TARGET_SCHEMAS
                + " WHERE schema_name = '" + r + "'"), "re-provisioning keeps the registered schemas");
    }

    @Test
    void FR_PLT_011_anUnlistedTargetSchemaIsRejected() throws SQLException {
        String r = bounded("mnt_list");
        pg.createTenantSchema(r, "mnt_list_unmigrated");
        String other = bounded("mnt_list_other");
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(r));
        String m = MaintenanceRole.roleName(r);
        try (Connection c = ds.getConnection()) {
            for (String schema : List.of("mnt_list_unmigrated", other, "public", "pg_catalog", "pg_temp")) {
                SQLException e = assertThrows(SQLException.class, () -> scalar(c, "SELECT " + m
                        + ".outbox_purge('" + schema + "', now() - interval '30 days', 10)"), schema);
                assertTrue(e.getMessage().contains("not a maintenance target"), e.getMessage());
                assertThrows(SQLException.class, () -> scalar(c, "SELECT " + m
                        + ".idempotency_purge('" + schema + "', now(), 10)"), schema);
                assertThrows(SQLException.class, () -> scalar(c, "SELECT count(*) FROM " + m
                        + ".inbox_expired_gaps('" + schema + "', now())"), schema);
            }
            // The service role may register only a schema it owns; never another service's.
            for (String schema : List.of(other, "public")) {
                assertThrows(SQLException.class, () -> scalar(c, "SELECT count(*) FROM (SELECT " + m + "."
                        + MaintenanceRole.REGISTER_TARGET_SCHEMA + "('" + schema + "')) x"), schema);
            }
            assertThrows(SQLException.class, () -> scalar(c, "INSERT INTO " + m + "." + MaintenanceRole.TARGET_SCHEMAS
                    + " VALUES ('public') RETURNING 1"), "the allowlist is not writable directly");
            // The migrated schema is listed by the migration helpers.
            assertEquals(0, scalar(c, "SELECT " + m + ".outbox_purge('" + r + "', now() - interval '30 days', 10)"));
        }
        // provisioningSql may list schemas too (superuser).
        pg.execute(pg.adminRole(), MaintenanceRole.provisioningSql(r, MaintenanceRole.DEFAULT_MIN_OUTBOX_RETENTION,
                MaintenanceRole.DEFAULT_GAP_TIMEOUT_FLOOR, "mnt_list_unmigrated"));
        assertEquals(1, adminScalar("SELECT count(*) FROM " + m + "." + MaintenanceRole.TARGET_SCHEMAS
                + " WHERE schema_name = 'mnt_list_unmigrated'"));
    }

    @Test
    void FR_PLT_011_idempotencyKeysNotYetExpiredSurviveAnyCutoff() throws SQLException {
        String r = bounded("mnt_idem");
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(r));
        insertOld(ds, MFI_A, Instant.now().minus(Duration.ofDays(30)));
        TenantContext.runAs(MFI_B, () -> {
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.execute("INSERT INTO idempotency_key (mfi_id, idempotency_key, request_hash, created_at, expires_at)"
                        + " VALUES ('" + MFI_B + "', gen_random_uuid(), 'h', now(), now() + interval '1 day')");
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        });
        String m = MaintenanceRole.roleName(r);
        try (Connection c = ds.getConnection()) {
            assertEquals(1, scalar(c, "SELECT " + m + ".idempotency_purge(current_schema()::name, 'infinity', 1000)"),
                    "only the expired key");
        }
        assertEquals(1L, (long) TenantContext.callAs(MFI_B, () -> count(ds, "idempotency_key")), "the live key survives");
    }

    @Test
    void FR_PLT_011_theGapSweepReturnsOnlyEventsOlderThanTheGapTimeoutFloor() throws SQLException {
        String r = bounded("mnt_gap");
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(r));
        for (String parkedAt : List.of("now()", "now() - interval '1 hour'")) {
            TenantContext.runAs(MFI_A, () -> {
                try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                    st.execute("INSERT INTO inbox_parked (mfi_id, consumer, event_id, aggregate_id, aggregate_seq, envelope,"
                            + " parked_at) VALUES ('" + MFI_A + "', 'c', gen_random_uuid(), 'agg', 2, '{}'::jsonb, " + parkedAt + ")");
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        String m = MaintenanceRole.roleName(r);
        try (Connection c = ds.getConnection()) {
            assertEquals(1, scalar(c, "SELECT count(*) FROM " + m + ".inbox_expired_gaps(current_schema()::name, 'infinity')"),
                    "the event held just now is not returned");
        }
    }

    @Test
    void FR_PLT_011_maxRowsHasAHardCeiling() throws SQLException {
        String r = bounded("mnt_ceil");
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(r));
        String m = MaintenanceRole.roleName(r);
        int over = MaintenanceRole.MAX_ROWS_CEILING + 1;
        try (Connection c = ds.getConnection()) {
            assertThrows(SQLException.class, () -> scalar(c, "SELECT " + m
                    + ".outbox_purge(current_schema()::name, now() - interval '30 days', " + over + ")"));
            assertThrows(SQLException.class, () -> scalar(c, "SELECT " + m
                    + ".idempotency_purge(current_schema()::name, now(), " + over + ")"));
            assertEquals(0, scalar(c, "SELECT " + m + ".outbox_purge(current_schema()::name, now() - interval '30 days', "
                    + MaintenanceRole.MAX_ROWS_CEILING + ")"));
        }
        assertThrows(IllegalArgumentException.class, () -> new OutboxRetentionJob(ds, CLOCK, Duration.ofDays(7), over));
        assertThrows(IllegalArgumentException.class, () -> new IdempotencyRetentionJob(ds, CLOCK, over));
    }

    // ---- 2: every placement the tenant directory lists ----

    @Test
    void FR_PLT_010_retentionJobsAndTheGapSweepReachLevel2SchemasAndLevel3Databases() {
        Instant old = NOW.minus(Duration.ofDays(30));
        for (UUID mfi : List.of(MFI_A, MFI_C, MFI_D)) {
            insertOld(placed, mfi, old);
        }
        TIME.set(NOW);
        // Other tests leave old level-1 rows in the shared schema too: at least one per placement.
        assertTrue(new OutboxRetentionJob(placed, CLOCK).purge() >= 3, "level 1, 2 and 3 outbox rows");
        assertTrue(new IdempotencyRetentionJob(placed, CLOCK).purge() >= 3, "level 1, 2 and 3 keys");
        for (UUID mfi : List.of(MFI_A, MFI_C, MFI_D)) {
            assertEquals(0L, (long) TenantContext.callAs(mfi, () -> count(placed, "outbox")));
            assertEquals(0L, (long) TenantContext.callAs(mfi, () -> count(placed, "idempotency_key")));
        }

        ExceptionPublisher exceptions = ExceptionPublisher.outbox(placed,
                OutboxPublisher.jdbc(placed, "collections", CLOCK, JSON, () -> null), "collections", CLOCK);
        OrderedInbox inbox = OrderedInbox.jdbc(placed, new DataSourceTransactionManager(placed), CLOCK, exceptions,
                GapPolicy.withDefaultTimeout(ExceptionSeverity.OPERATIONAL, "OPERATIONS_SUPPORT", Duration.ofHours(4)));
        for (UUID mfi : List.of(MFI_A, MFI_C, MFI_D)) {
            EventEnvelope ahead = new EventEnvelope(UUID.randomUUID(), "loan.RepaymentAllocated", 1, mfi,
                    "loan-servicing", UUID.randomUUID().toString(), 2, NOW, null, null, JSON.valueToTree(Map.of()));
            assertEquals(OrderedInbox.Delivery.PARKED, inbox.handleInOrder("collections", ahead, e -> { }));
        }
        TIME.set(NOW.plus(Duration.ofHours(1)));
        assertEquals(3, inbox.escalateExpiredGaps(), "held events in every placement go to the exception queue");
        assertThrows(IllegalStateException.class, () -> TenantContext.runAs(MFI_A, () -> inbox.escalateExpiredGaps()));
    }

    // ---- 3: behavioural isolation of every chassis table ----

    @Test
    void FR_PLT_011_inboxOrderingExceptionAndSequenceTablesAreIsolatedBetweenMfis() {
        pg.assertIsolated(role, SCHEMA + "." + InboxTables.PARKED, "INSERT INTO " + SCHEMA + ".inbox_parked"
                + " (mfi_id, consumer, event_id, aggregate_id, aggregate_seq, envelope, parked_at)"
                + " VALUES (?, 'c', gen_random_uuid(), 'agg', 2, '{}'::jsonb, now())");
        pg.assertIsolated(role, SCHEMA + "." + InboxTables.AGGREGATE_SEQ, "INSERT INTO " + SCHEMA + ".inbox_aggregate_seq"
                + " (mfi_id, consumer, aggregate_id, last_seq) VALUES (?, 'c', gen_random_uuid()::text, 1)");
        pg.assertIsolated(role, SCHEMA + "." + ExceptionTables.RAISED_EXCEPTION, "INSERT INTO " + SCHEMA
                + ".raised_exception (mfi_id, exception_id, type, source_service, source_record_type, source_record_id,"
                + " raised_at) VALUES (?, gen_random_uuid(), 'T', 's', 'r', '1', now())");
        pg.assertIsolated(role, SCHEMA + "." + OutboxTables.AGGREGATE_SEQ, "INSERT INTO " + SCHEMA
                + ".outbox_aggregate_seq (mfi_id, aggregate_id, last_seq) VALUES (?, gen_random_uuid()::text, 1)");
    }
}
