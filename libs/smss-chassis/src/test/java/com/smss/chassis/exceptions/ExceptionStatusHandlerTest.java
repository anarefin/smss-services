package com.smss.chassis.exceptions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.inbox.InboxGuard;
import com.smss.chassis.inbox.InboxTables;
import com.smss.chassis.outbox.OutboxPublisher;
import com.smss.chassis.outbox.OutboxTables;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.testing.RlsTestHarness;
import com.smss.chassis.tenant.TenantDataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * smss-chassis#10 (D-04): the raising service consumes exceptions.StatusChanged for the exceptions it
 * raised, through its inbox; status changes of other services' exceptions are ignored.
 */
class ExceptionStatusHandlerTest {

    private static final String SCHEMA = "exc_status_svc";
    private static final String CONSUMER = "payment-tracker";
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000011aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000011bb");
    private static final Instant NOW = Instant.parse("2026-12-01T09:00:00Z");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static DataSource ds;
    private static TransactionTemplate tx;
    private static JdbcTemplate jdbc;
    private static ExceptionPublisher exceptions;
    private static InboxGuard inbox;
    private static ExceptionStatusHandler statuses;

    @BeforeAll
    static void schema() {
        RlsTestHarness pg = RlsTestHarness.shared();
        String role = pg.createServiceSchema(SCHEMA);
        pg.execute(role, OutboxTables.migrationSql(SCHEMA) + InboxTables.migrationSql(SCHEMA)
                + ExceptionTables.migrationSql(SCHEMA));
        ds = TenantDataSource.wrap(pg.serviceDataSource(role));
        DataSourceTransactionManager tm = new DataSourceTransactionManager(ds);
        tx = new TransactionTemplate(tm);
        jdbc = new JdbcTemplate(ds);
        SmssClock clock = SmssClock.fixed(NOW, SmssClock.EAT);
        exceptions = ExceptionPublisher.outbox(ds, OutboxPublisher.jdbc(ds, CONSUMER, clock, JSON, () -> null),
                CONSUMER, clock);
        inbox = InboxGuard.jdbc(ds, tm, clock);
        statuses = new ExceptionStatusHandler(ds, clock);
    }

    private static UUID raise(UUID mfiId) {
        return TenantContext.callAs(mfiId, () -> tx.execute(s -> exceptions.raise(new RaisedException(
                "PAYMENT_UNMATCHED", ExceptionSeverity.FINANCIAL, "payment", "p-1", null, "BRANCH_ACCOUNTANT",
                Duration.ofHours(24), null))));
    }

    private static EventEnvelope statusChanged(UUID mfiId, UUID exceptionId, String status, Instant at) {
        return statusChanged("exceptions-recon", mfiId, exceptionId, status, at);
    }

    private static EventEnvelope statusChanged(String source, UUID mfiId, UUID exceptionId, String status, Instant at) {
        return new EventEnvelope(UUID.randomUUID(), ExceptionStatusHandler.STATUS_CHANGED, 1, mfiId,
                source, exceptionId.toString(), 1, at, null, null,
                JSON.valueToTree(Map.of(ExceptionStatusHandler.EXCEPTION_ID_FIELD, exceptionId.toString(),
                        ExceptionStatusHandler.STATUS_FIELD, status, "severity", "financial", "blocks_close", true)));
    }

    private static String storedStatus(UUID mfiId, UUID exceptionId) {
        return TenantContext.callAs(mfiId, () -> jdbc.queryForObject(
                "SELECT status FROM raised_exception WHERE exception_id = ?", String.class, exceptionId));
    }

    @Test
    void D04_statusChangedOfAnOwnExceptionReachesTheServiceThroughTheInbox() {
        UUID id = raise(MFI_A);
        List<ExceptionStatusChange> seen = new ArrayList<>();
        EventEnvelope event = statusChanged(MFI_A, id, "IN_PROGRESS", NOW.plusSeconds(60));

        assertTrue(inbox.handleOnce(CONSUMER, event, e -> assertTrue(statuses.handle(e, seen::add))));
        assertFalse(inbox.handleOnce(CONSUMER, event, e -> statuses.handle(e, seen::add)), "redelivery is a no-op");

        assertEquals(1, seen.size());
        ExceptionStatusChange change = seen.getFirst();
        assertEquals(id, change.exceptionId());
        assertEquals("IN_PROGRESS", change.status());
        assertEquals("PAYMENT_UNMATCHED", change.type());
        assertEquals("payment", change.sourceRecordType());
        assertEquals("p-1", change.sourceRecordId());
        assertEquals(NOW.plusSeconds(60), change.changedAt());
        assertTrue(change.payload().get("blocks_close").asBoolean());
        assertEquals("IN_PROGRESS", storedStatus(MFI_A, id));
    }

    @Test
    void D04_anOlderStatusChangeDoesNotOverwriteANewerOne() {
        UUID id = raise(MFI_A);
        List<ExceptionStatusChange> seen = new ArrayList<>();
        inbox.handleOnce(CONSUMER, statusChanged(MFI_A, id, "CLOSED", NOW.plusSeconds(120)), e -> statuses.handle(e, seen::add));
        inbox.handleOnce(CONSUMER, statusChanged(MFI_A, id, "IN_PROGRESS", NOW.plusSeconds(60)), e -> statuses.handle(e, seen::add));
        assertEquals(2, seen.size());
        assertEquals("CLOSED", storedStatus(MFI_A, id));
    }

    @Test
    void D04_statusChangesOfOtherServicesOrMfisExceptionsAreIgnored() {
        UUID ofMfiA = raise(MFI_A);
        List<ExceptionStatusChange> seen = new ArrayList<>();
        assertTrue(inbox.handleOnce(CONSUMER, statusChanged(MFI_B, ofMfiA, "IN_PROGRESS", NOW),
                e -> assertFalse(statuses.handle(e, seen::add))));
        assertTrue(inbox.handleOnce(CONSUMER, statusChanged(MFI_A, UUID.randomUUID(), "IN_PROGRESS", NOW),
                e -> assertFalse(statuses.handle(e, seen::add))));
        assertEquals(List.of(), seen);
        assertEquals(null, storedStatus(MFI_A, ofMfiA));
    }

    @Test
    void D04_onlyStatusChangedEventsWithAnExceptionIdAndStatusAreAccepted() {
        UUID id = raise(MFI_A);
        EventEnvelope other = new EventEnvelope(UUID.randomUUID(), "loan.RepaymentAllocated", 1, MFI_A,
                "loan-servicing", "l-1", 1, NOW, null, null, JSON.valueToTree(Map.of()));
        EventEnvelope noStatus = new EventEnvelope(UUID.randomUUID(), ExceptionStatusHandler.STATUS_CHANGED, 1, MFI_A,
                "exceptions-recon", id.toString(), 1, NOW, null, null,
                JSON.valueToTree(Map.of(ExceptionStatusHandler.EXCEPTION_ID_FIELD, id.toString())));
        EventEnvelope badId = new EventEnvelope(UUID.randomUUID(), ExceptionStatusHandler.STATUS_CHANGED, 1, MFI_A,
                "exceptions-recon", "x", 1, NOW, null, null,
                JSON.valueToTree(Map.of(ExceptionStatusHandler.EXCEPTION_ID_FIELD, "x", ExceptionStatusHandler.STATUS_FIELD, "OPEN")));
        for (EventEnvelope e : List.of(other, noStatus, badId)) {
            assertThrows(IllegalArgumentException.class,
                    () -> TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(s -> statuses.handle(e, c -> { }))));
        }
    }

    // ---- security fixes: only the configured producer, no far-future occurred_at ----

    private static void handleAs(ExceptionStatusHandler handler, EventEnvelope e) {
        TenantContext.runAs(e.mfiId(), () -> tx.executeWithoutResult(s -> handler.handle(e, c -> {
            throw new AssertionError("callback ran for a rejected event");
        })));
    }

    @Test
    void D04_SEC_statusChangedFromAnotherSourceIsRejected() {
        UUID id = raise(MFI_A);
        assertEquals("exceptions-recon", ExceptionStatusHandler.DEFAULT_PRODUCER);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> handleAs(statuses, statusChanged("loan-servicing", MFI_A, id, "CLOSED", NOW)));
        assertTrue(e.getMessage().contains("loan-servicing"), e.getMessage());
        assertEquals(null, storedStatus(MFI_A, id));
    }

    @Test
    void D04_SEC_theProducerIsConfigurable() {
        UUID id = raise(MFI_A);
        ExceptionStatusHandler custom = new ExceptionStatusHandler(ds, SmssClock.fixed(NOW, SmssClock.EAT),
                "exceptions-recon-v2", ExceptionStatusHandler.DEFAULT_MAX_FUTURE_SKEW);
        assertThrows(IllegalArgumentException.class,
                () -> handleAs(custom, statusChanged(MFI_A, id, "CLOSED", NOW)));
        assertTrue(TenantContext.<Boolean>callAs(MFI_A, () -> tx.execute(s -> custom.handle(
                statusChanged("exceptions-recon-v2", MFI_A, id, "CLOSED", NOW), c -> { }))));
        assertEquals("CLOSED", storedStatus(MFI_A, id));
    }

    @Test
    void D04_SEC_anOccurredAtTooFarInTheFutureIsRejected() {
        UUID id = raise(MFI_A);
        assertEquals(Duration.ofMinutes(5), ExceptionStatusHandler.DEFAULT_MAX_FUTURE_SKEW);
        assertThrows(IllegalArgumentException.class,
                () -> handleAs(statuses, statusChanged(MFI_A, id, "CLOSED", NOW.plus(Duration.ofDays(3650)))));
        assertThrows(IllegalArgumentException.class,
                () -> handleAs(statuses, statusChanged(MFI_A, id, "CLOSED", NOW.plus(Duration.ofMinutes(5)).plusSeconds(1))));
        assertEquals(null, storedStatus(MFI_A, id));
        assertTrue(TenantContext.<Boolean>callAs(MFI_A, () -> tx.execute(s -> statuses.handle(
                statusChanged(MFI_A, id, "IN_PROGRESS", NOW.plus(Duration.ofMinutes(5))), c -> { }))));
        assertEquals("IN_PROGRESS", storedStatus(MFI_A, id));

        ExceptionStatusHandler strict = new ExceptionStatusHandler(ds, SmssClock.fixed(NOW, SmssClock.EAT),
                ExceptionStatusHandler.DEFAULT_PRODUCER, Duration.ofSeconds(10));
        assertThrows(IllegalArgumentException.class,
                () -> handleAs(strict, statusChanged(MFI_A, id, "CLOSED", NOW.plusSeconds(11))));
    }
}
