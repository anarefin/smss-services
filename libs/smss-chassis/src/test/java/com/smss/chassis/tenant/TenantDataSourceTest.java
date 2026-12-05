package com.smss.chassis.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.testing.RlsTestHarness;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * FR-PLT-010/012 and D-28 on real PostgreSQL: connections drawn by JdbcTemplate and by Hibernate (JPA)
 * carry app.mfi_id before the first statement, lose it when returned to the pool, and see zero rows
 * without a tenant; the same service code serves tenancy levels 1, 2 and 3.
 */
class TenantDataSourceTest {

    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-00000000000a");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-00000000000b");
    private static final UUID MFI_C = UUID.fromString("0192ab00-0000-7000-8000-00000000000c");
    private static final UUID MFI_UNPLACED = UUID.fromString("0192ab00-0000-7000-8000-0000000000ff");

    private static RlsTestHarness pg;
    private static String role;
    private static SingleConnectionDataSource dedicatedPool;

    /** JPA entity of the test service; the same mapping serves every tenancy level. */
    @Entity(name = "Item")
    @Table(name = "item")
    public static class Item {
        @Id
        UUID id;
        @Column(name = "mfi_id", nullable = false)
        UUID mfiId;
        String name;

        public Item() {
        }

        Item(UUID mfiId, String name) {
            this.id = UUID.randomUUID();
            this.mfiId = mfiId;
            this.name = name;
        }
    }

    private static final String CREATE_ITEM = "CREATE TABLE item (id uuid PRIMARY KEY, name text NOT NULL);";

    @BeforeAll
    static void schema() {
        pg = RlsTestHarness.shared();
        role = pg.createServiceSchema("tds_svc");
        // Level 1: shared tables in the service schema.
        pg.execute(role, CREATE_ITEM + TenantDataSource.rlsMigrationSql("tds_svc", "item"));
        // Level 2: MFI B has its own schema for this service, same migrations.
        pg.createTenantSchema(role, "tds_svc_mfi_b");
        pg.execute(role, "SET search_path = tds_svc_mfi_b;" + CREATE_ITEM
                + TenantDataSource.rlsMigrationSql("tds_svc_mfi_b", "item"));
        // Level 3: MFI C has its own database, same migrations.
        pg.createDedicatedDatabase("tds_mfi_c", role);
        pg.execute(role, "tds_mfi_c", CREATE_ITEM + TenantDataSource.rlsMigrationSql("tds_svc", "item"));
        dedicatedPool = new SingleConnectionDataSource();
        dedicatedPool.setSuppressClose(true);
        try {
            dedicatedPool.setUrl(pg.serviceDataSource(role, "tds_mfi_c").getConnection().getMetaData().getURL());
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        dedicatedPool.setUsername(role);
        dedicatedPool.setPassword(RlsTestHarness.SERVICE_PASSWORD);
    }

    @AfterAll
    static void close() {
        dedicatedPool.destroy();
    }

    private static TenantDirectory directory() {
        return mfiId -> {
            if (mfiId.equals(MFI_A)) {
                return Optional.of(TenantPlacement.pooled(mfiId));
            }
            if (mfiId.equals(MFI_B)) {
                return Optional.of(TenantPlacement.dedicatedSchema(mfiId, "tds_svc_mfi_b"));
            }
            if (mfiId.equals(MFI_C)) {
                return Optional.of(TenantPlacement.dedicatedDatabase(mfiId, "tds_mfi_c"));
            }
            return Optional.empty();
        };
    }

    private static DataSource allLevels() {
        return TenantDataSource.wrap(pg.serviceDataSource(role), TenantDirectory.cached(directory()),
                db -> db.equals("tds_mfi_c") ? dedicatedPool : null);
    }

    // ---- the service code under test: identical for every tenant and level ----

    private static void addItem(JdbcTemplate jdbc, String name) {
        jdbc.update("INSERT INTO item (id, mfi_id, name) VALUES (?, ?, ?)", UUID.randomUUID(), TenantContext.require(), name);
    }

    private static List<String> itemNames(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT name FROM item ORDER BY name", String.class);
    }

    // ---- tests ----

    @Test
    void FR_PLT_010_jdbcTemplateConnectionsCarryTheTenantSettingBeforeTheFirstStatement() {
        JdbcTemplate jdbc = new JdbcTemplate(TenantDataSource.wrap(pg.serviceDataSource(role)));
        String setting = TenantContext.callAs(MFI_A,
                () -> jdbc.queryForObject("SELECT current_setting('app.mfi_id')", String.class));
        assertEquals(MFI_A.toString(), setting);
    }

    @Test
    void D_28_settingIsClearedWhenTheConnectionGoesBackToThePool() throws SQLException {
        SingleConnectionDataSource pool = new SingleConnectionDataSource(
                pg.serviceDataSource(role).getConnection(), true);
        try {
            DataSource tenantScoped = TenantDataSource.wrap(pool);
            JdbcTemplate jdbc = new JdbcTemplate(tenantScoped);
            TenantContext.runAs(MFI_A, () -> addItem(jdbc, "pooled-a"));
            try (Connection physical = pool.getConnection()) {
                assertEquals("", new JdbcTemplate(new SingleConnectionDataSource(physical, true))
                        .queryForObject("SELECT current_setting('app.mfi_id', true)", String.class),
                        "the pooled physical connection must not keep MFI A's setting");
            }
            assertEquals(List.of(), itemNames(jdbc), "the next borrower without tenant sees nothing");
            assertTrue(TenantContext.callAs(MFI_A, () -> itemNames(jdbc)).contains("pooled-a"));
        } finally {
            pool.destroy();
        }
    }

    @Test
    void D_28_settingSurvivesAPoolThatHandsOutConnectionsWithAutoCommitOff() throws SQLException {
        Connection raw = pg.serviceDataSource(role).getConnection();
        raw.setAutoCommit(false);
        SingleConnectionDataSource pool = new SingleConnectionDataSource(raw, true);
        try {
            JdbcTemplate jdbc = new JdbcTemplate(TenantDataSource.wrap(pool));
            TenantContext.runAs(MFI_A, () -> {
                try (Connection c = jdbc.getDataSource().getConnection()) {
                    c.rollback();
                    assertEquals(MFI_A.toString(), new JdbcTemplate(new SingleConnectionDataSource(c, true))
                            .queryForObject("SELECT current_setting('app.mfi_id')", String.class),
                            "a caller's rollback must not drop the tenant");
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            });
            assertEquals("", new JdbcTemplate(new SingleConnectionDataSource(raw, true))
                    .queryForObject("SELECT current_setting('app.mfi_id', true)", String.class));
        } finally {
            pool.destroy();
        }
    }

    @Test
    void FR_PLT_010_jpaAndJdbcTemplateShareTheSameTenantScoping() {
        DataSource ds = TenantDataSource.wrap(pg.serviceDataSource(role));
        try (SessionFactory jpa = sessionFactory(ds)) {
            TenantContext.runAs(MFI_A, () -> jpa.inTransaction(s -> s.persist(new Item(MFI_A, "jpa-a"))));
            JdbcTemplate jdbc = new JdbcTemplate(ds);
            TenantContext.runAs(MFI_B, () -> addItem(jdbc, "jdbc-b"));

            List<String> seenByJpaAsA = TenantContext.callAs(MFI_A, () -> jpa.fromTransaction(s ->
                    s.createSelectionQuery("select i.name from Item i", String.class).getResultList()));
            assertTrue(seenByJpaAsA.contains("jpa-a"));
            assertFalse(seenByJpaAsA.contains("jdbc-b"), "JPA as MFI A must not see MFI B's row");
            List<String> seenByJdbcAsB = TenantContext.callAs(MFI_B, () -> itemNames(jdbc));
            assertTrue(seenByJdbcAsB.contains("jdbc-b"));
            assertFalse(seenByJdbcAsB.contains("jpa-a"));
            assertEquals(List.of(), jpa.fromTransaction(s ->
                    s.createSelectionQuery("select i.name from Item i", String.class).getResultList()),
                    "JPA without tenant sees zero rows");
        }
    }

    @Test
    void FR_PLT_010_jpaCannotWriteARowForAnotherTenant() {
        try (SessionFactory jpa = sessionFactory(TenantDataSource.wrap(pg.serviceDataSource(role)))) {
            assertThrows(RuntimeException.class, () -> TenantContext.runAs(MFI_A,
                    () -> jpa.inTransaction(s -> s.persist(new Item(MFI_B, "smuggled")))));
        }
    }

    @Test
    void FR_PLT_012_queryWithoutTenantReturnsZeroRowsAndNoError() {
        JdbcTemplate jdbc = new JdbcTemplate(TenantDataSource.wrap(pg.serviceDataSource(role)));
        TenantContext.runAs(MFI_A, () -> addItem(jdbc, "visible-only-to-a"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM item", Integer.class));
        assertEquals(List.of(), jdbc.queryForList("SELECT * FROM item WHERE name = 'visible-only-to-a'"));
        // Even the raw role connection, where app.mfi_id was never set, gets zero rows rather than a cast error.
        assertEquals(0, new JdbcTemplate(pg.serviceDataSource(role)).queryForObject("SELECT count(*) FROM item", Integer.class));
    }

    @Test
    void FR_PLT_012_writeWithoutTenantIsRefusedWithoutRevealingSchemaNames() {
        JdbcTemplate jdbc = new JdbcTemplate(TenantDataSource.wrap(pg.serviceDataSource(role)));
        DataAccessException e = assertThrows(DataAccessException.class,
                () -> jdbc.update("INSERT INTO item (id, mfi_id, name) VALUES (?, ?, 'x')", UUID.randomUUID(), MFI_A));
        assertTrue(e.getMostSpecificCause().getMessage().contains("row-level security"), e.getMostSpecificCause().getMessage());
    }

    @Test
    void FR_PLT_010_sameServiceCodeServesTenancyLevelsOneTwoAndThree() {
        JdbcTemplate jdbc = new JdbcTemplate(allLevels());
        TenantContext.runAs(MFI_A, () -> addItem(jdbc, "level1-a"));
        TenantContext.runAs(MFI_B, () -> addItem(jdbc, "level2-b"));
        TenantContext.runAs(MFI_C, () -> addItem(jdbc, "level3-c"));

        assertEquals(List.of("level1-a"), TenantContext.callAs(MFI_A, () -> itemNames(jdbc)).stream()
                .filter(n -> n.startsWith("level")).toList());
        assertEquals(List.of("level2-b"), TenantContext.callAs(MFI_B, () -> itemNames(jdbc)));
        assertEquals(List.of("level3-c"), TenantContext.callAs(MFI_C, () -> itemNames(jdbc)));

        JdbcTemplate admin = new JdbcTemplate(pg.adminDataSource());
        assertEquals(1, admin.queryForObject("SELECT count(*) FROM tds_svc_mfi_b.item", Integer.class),
                "level 2 rows live in the MFI's own schema");
        assertEquals(0, admin.queryForObject("SELECT count(*) FROM tds_svc.item WHERE mfi_id = ?", Integer.class, MFI_B));
        assertEquals(0, admin.queryForObject("SELECT count(*) FROM tds_svc.item WHERE mfi_id = ?", Integer.class, MFI_C),
                "level 3 rows live in the MFI's own database");
    }

    @Test
    void FR_PLT_010_jpaServesTenancyLevelsOneTwoAndThree() {
        try (SessionFactory jpa = sessionFactory(allLevels())) {
            for (UUID mfi : List.of(MFI_A, MFI_B, MFI_C)) {
                TenantContext.runAs(mfi, () -> jpa.inTransaction(s -> s.persist(new Item(mfi, "jpa-level-" + mfi))));
            }
            for (UUID mfi : List.of(MFI_A, MFI_B, MFI_C)) {
                List<UUID> owners = TenantContext.callAs(mfi, () -> jpa.fromTransaction(s ->
                        s.createSelectionQuery("select i.mfiId from Item i", UUID.class).getResultList()));
                assertTrue(owners.contains(mfi));
                assertTrue(owners.stream().allMatch(mfi::equals), "only " + mfi + "'s rows: " + owners);
            }
        }
    }

    @Test
    void FR_PLT_010_level2SchemaIsResetWhenTheConnectionGoesBackToThePool() throws SQLException {
        SingleConnectionDataSource pool = new SingleConnectionDataSource(pg.serviceDataSource(role).getConnection(), true);
        try {
            JdbcTemplate jdbc = new JdbcTemplate(TenantDataSource.wrap(pool, directory(), db -> null));
            assertEquals("tds_svc_mfi_b", TenantContext.callAs(MFI_B,
                    () -> jdbc.queryForObject("SELECT current_schema()", String.class)));
            assertEquals("tds_svc", jdbc.queryForObject("SELECT current_schema()", String.class));
        } finally {
            pool.destroy();
        }
    }

    @Test
    void FR_PLT_010_unplacedTenantGetsNoConnectionAndNoSchemaNameInTheError() {
        JdbcTemplate jdbc = new JdbcTemplate(allLevels());
        DataAccessException e = assertThrows(DataAccessException.class,
                () -> TenantContext.runAs(MFI_UNPLACED, () -> itemNames(jdbc)));
        assertFalse(e.getMessage().contains("tds_svc"), e.getMessage());

        JdbcTemplate noPool = new JdbcTemplate(TenantDataSource.wrap(pg.serviceDataSource(role), directory(), db -> null));
        DataAccessException missingPool = assertThrows(DataAccessException.class,
                () -> TenantContext.runAs(MFI_C, () -> itemNames(noPool)));
        assertFalse(missingPool.getMessage().contains("tds_mfi_c"), missingPool.getMessage());
    }

    @Test
    void FR_PLT_010_wrappedDataSourceStillUnwrapsToThePool() throws SQLException {
        SingleConnectionDataSource pool = new SingleConnectionDataSource(pg.serviceDataSource(role).getConnection(), true);
        try {
            DataSource ds = TenantDataSource.wrap(pool);
            assertTrue(ds.isWrapperFor(SingleConnectionDataSource.class));
            assertSame(pool, ds.unwrap(SingleConnectionDataSource.class));
            assertSame(ds, ds.unwrap(DataSource.class));
            assertTrue(ds.toString().startsWith("TenantDataSource["));
            assertEquals(ds, ds);
            assertEquals(System.identityHashCode(ds), ds.hashCode());
            assertEquals(0, ds.getLoginTimeout());
            Connection c = TenantDataSource.wrap(pg.serviceDataSource(role)).getConnection(role, RlsTestHarness.SERVICE_PASSWORD);
            assertTrue(c.toString().startsWith("TenantConnection["));
            assertEquals(c, c);
            assertEquals(System.identityHashCode(c), c.hashCode());
            assertTrue(c.isWrapperFor(Connection.class));
            c.close();
            c.close();
        } finally {
            pool.destroy();
        }
    }

    @Test
    void D_28_aConnectionThatCannotBeClearedIsNeverReturnedToThePool() throws SQLException {
        Connection raw = pg.serviceDataSource(role).getConnection();
        SingleConnectionDataSource pool = new SingleConnectionDataSource(raw, true);
        try {
            Connection c = TenantContext.callAs(MFI_A, () -> {
                try {
                    return TenantDataSource.wrap(pool).getConnection();
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            });
            int pid = new JdbcTemplate(new SingleConnectionDataSource(c, true))
                    .queryForObject("SELECT pg_backend_pid()", Integer.class);
            new JdbcTemplate(pg.adminDataSource()).queryForObject("SELECT pg_terminate_backend(?)", Boolean.class, pid);

            assertThrows(SQLException.class, c::close, "a failed clear must surface, not be swallowed");
            assertTrue(raw.isClosed(), "the physical connection is closed, not handed back");
        } finally {
            pool.destroy();
        }
    }

    private static SessionFactory sessionFactory(DataSource ds) {
        Configuration cfg = new Configuration().addAnnotatedClass(Item.class);
        cfg.getProperties().put("hibernate.connection.datasource", ds);
        cfg.setProperty("hibernate.hbm2ddl.auto", "none");
        cfg.setProperty("hibernate.boot.allow_jdbc_metadata_access", "false");
        cfg.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        return cfg.buildSessionFactory();
    }
}
