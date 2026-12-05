package com.smss.chassis.exceptions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.outbox.OutboxPublisher;
import com.smss.chassis.outbox.OutboxTables;
import com.smss.chassis.tenant.MissingTenantException;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.testing.OutboxTestSupport;
import com.smss.chassis.testing.RlsTestHarness;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * smss-chassis#10 (D-04) on real PostgreSQL with RLS on: raising and resolving an exception writes
 * exception.Raised / exception.Resolved to the outbox in the caller's transaction, matching the
 * published schemas.
 */
class ExceptionPublisherTest {

    private static final String SCHEMA = "exc_svc";
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000010aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000010bb");
    private static final UUID USER = UUID.fromString("0192ab00-0000-7000-8000-0000000010cc");
    private static final Instant NOW = Instant.parse("2026-12-01T09:00:00.123456Z");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String RAISED_SCHEMA = OutboxTestSupport.ID_PREFIX + "smss-chassis/events/ExceptionRaised.json";
    private static final String RESOLVED_SCHEMA = OutboxTestSupport.ID_PREFIX + "smss-chassis/events/ExceptionResolved.json";

    private static RlsTestHarness pg;
    private static DataSource ds;
    private static TransactionTemplate tx;
    private static JdbcTemplate jdbc;
    private static ExceptionPublisher exceptions;

    @BeforeAll
    static void schema() {
        pg = RlsTestHarness.shared();
        String role = pg.createServiceSchema(SCHEMA);
        pg.execute(role, "CREATE TABLE payment (id uuid PRIMARY KEY, state text NOT NULL);"
                + TenantDataSource.rlsMigrationSql(SCHEMA, "payment")
                + OutboxTables.migrationSql(SCHEMA)
                + ExceptionTables.migrationSql(SCHEMA)
                + ExceptionTables.migrationSql(SCHEMA)); // repeatable
        ds = TenantDataSource.wrap(pg.serviceDataSource(role));
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        jdbc = new JdbcTemplate(ds);
        SmssClock clock = SmssClock.fixed(NOW, SmssClock.EAT);
        exceptions = ExceptionPublisher.outbox(ds,
                OutboxPublisher.jdbc(ds, "payment-tracker", clock, JSON, () -> "ptx-7"), "payment-tracker", clock);
    }

    static RaisedException unmatched(String paymentId) {
        return new RaisedException("PAYMENT_UNMATCHED", ExceptionSeverity.FINANCIAL, "payment", paymentId,
                null, "BRANCH_ACCOUNTANT", Duration.ofHours(24), "No loan matches the reference");
    }

    private static List<JsonNode> events(UUID mfiId, UUID exceptionId) {
        return TenantContext.callAs(mfiId, () -> OutboxTestSupport.envelopes(ds, exceptionId.toString()).stream()
                .map(JSON::readTree).toList());
    }

    @Test
    void D04_raiseWritesExceptionRaisedInTheCallersTransactionMatchingTheSchema() {
        UUID paymentId = UUID.randomUUID();
        UUID id = TenantContext.callAs(MFI_A, () -> tx.execute(s -> {
            jdbc.update("INSERT INTO payment (id, mfi_id, state) VALUES (?, ?, 'UNMATCHED')",
                    paymentId, TenantContext.require());
            return exceptions.raise(unmatched(paymentId.toString()));
        }));

        List<JsonNode> events = events(MFI_A, id);
        assertEquals(1, events.size());
        JsonNode raised = events.getFirst();
        assertEquals(List.of(), OutboxTestSupport.schemaErrors(RAISED_SCHEMA, raised.toString()));
        assertEquals("exception.Raised", raised.get("event_type").asString());
        assertEquals(MFI_A.toString(), raised.get("mfi_id").asString());
        assertEquals(1, raised.get("aggregate_seq").asLong());
        JsonNode p = raised.get("payload");
        assertEquals(id.toString(), p.get("exception_id").asString());
        assertEquals("PAYMENT_UNMATCHED", p.get("type").asString());
        assertEquals("financial", p.get("severity").asString());
        assertEquals("payment-tracker", p.get("source_service").asString());
        assertEquals("payment", p.get("source_record").get("type").asString());
        assertEquals(paymentId.toString(), p.get("source_record").get("id").asString());
        assertTrue(p.get("branch_id").isNull());
        assertEquals("BRANCH_ACCOUNTANT", p.get("owner_role").asString());
        assertEquals("PT24H", p.get("sla").asString());
        assertEquals("No loan matches the reference", p.get("detail").asString());
        // RLS: the other MFI sees nothing.
        assertEquals(List.of(), events(MFI_B, id));
    }

    @Test
    void D04_raiseRollsBackWithTheCallersTransaction() {
        UUID[] id = new UUID[1];
        assertThrows(IllegalStateException.class, () -> TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(s -> {
            id[0] = exceptions.raise(unmatched(UUID.randomUUID().toString()));
            throw new IllegalStateException("caller fails");
        })));
        assertEquals(List.of(), events(MFI_A, id[0]));
        assertThrows(IllegalArgumentException.class, () -> TenantContext.runAs(MFI_A,
                () -> tx.executeWithoutResult(s -> exceptions.resolve(id[0], "never raised", null))));
    }

    @Test
    void D04_raiseOutsideATransactionOrWithoutTenantIsRefused() {
        TenantContext.runAs(MFI_A, () -> assertThrows(IllegalStateException.class,
                () -> exceptions.raise(unmatched("p-1"))));
        assertThrows(MissingTenantException.class,
                () -> tx.executeWithoutResult(s -> exceptions.raise(unmatched("p-1"))));
    }

    @Test
    void D04_resolveWritesExceptionResolvedMatchingTheSchema() {
        String paymentId = UUID.randomUUID().toString();
        UUID id = TenantContext.callAs(MFI_A, () -> tx.execute(s -> exceptions.raise(unmatched(paymentId))));
        TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(s -> exceptions.resolve(id, "Matched by hand", USER)));

        List<JsonNode> events = events(MFI_A, id);
        assertEquals(2, events.size());
        JsonNode resolved = events.get(1);
        assertEquals(List.of(), OutboxTestSupport.schemaErrors(RESOLVED_SCHEMA, resolved.toString()));
        assertEquals("exception.Resolved", resolved.get("event_type").asString());
        assertEquals(2, resolved.get("aggregate_seq").asLong());
        JsonNode p = resolved.get("payload");
        assertEquals(id.toString(), p.get("exception_id").asString());
        assertEquals("PAYMENT_UNMATCHED", p.get("type").asString());
        assertEquals("payment-tracker", p.get("source_service").asString());
        assertEquals(paymentId, p.get("source_record").get("id").asString());
        assertEquals("Matched by hand", p.get("resolution").asString());
        assertEquals(USER.toString(), p.get("resolved_by").asString());

        // Resolving twice is refused; an automatic resolution has resolved_by null.
        assertThrows(IllegalStateException.class, () -> TenantContext.runAs(MFI_A,
                () -> tx.executeWithoutResult(s -> exceptions.resolve(id, "again", null))));
        UUID auto = TenantContext.callAs(MFI_A, () -> tx.execute(s -> exceptions.raise(unmatched(paymentId))));
        TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(s -> exceptions.resolve(auto, null, null)));
        JsonNode autoResolved = events(MFI_A, auto).get(1);
        assertEquals(List.of(), OutboxTestSupport.schemaErrors(RESOLVED_SCHEMA, autoResolved.toString()));
        assertTrue(autoResolved.get("payload").get("resolved_by").isNull());
    }

    @Test
    void D04_anotherMfiCannotResolveTheException() {
        UUID id = TenantContext.callAs(MFI_A, () -> tx.execute(s -> exceptions.raise(unmatched("p-2"))));
        assertThrows(IllegalArgumentException.class, () -> TenantContext.runAs(MFI_B,
                () -> tx.executeWithoutResult(s -> exceptions.resolve(id, "not mine", null))));
        assertFalse(events(MFI_A, id).isEmpty());
    }

    @Test
    void D04_subSecondSlaIsRefusedBecauseTheSchemaDurationHasWholeSeconds() {
        RaisedException e = new RaisedException("X", ExceptionSeverity.OPERATIONAL, "r", "1", null, "OPS",
                Duration.ofMillis(1500), null);
        assertThrows(IllegalArgumentException.class, () -> TenantContext.runAs(MFI_A,
                () -> tx.executeWithoutResult(s -> exceptions.raise(e))));
    }

    @Test
    void D04_exceptionTableIsTenantScoped() {
        pg.assertTenantScoped(SCHEMA, ExceptionTables.RAISED_EXCEPTION);
    }
}
