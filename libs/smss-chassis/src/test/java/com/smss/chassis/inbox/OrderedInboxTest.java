package com.smss.chassis.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.auth.CallerIdentity;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.exceptions.ExceptionPublisher;
import com.smss.chassis.exceptions.ExceptionSeverity;
import com.smss.chassis.exceptions.ExceptionTables;
import com.smss.chassis.inbox.OrderedInbox.Delivery;
import com.smss.chassis.outbox.OutboxPublisher;
import com.smss.chassis.outbox.OutboxTables;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.testing.OutboxTestSupport;
import com.smss.chassis.testing.RlsTestHarness;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * smss-chassis#10, §18.3 out-of-order rule (OI-17) on real PostgreSQL with RLS on: consumers process
 * in aggregate_seq order per aggregate; an event that arrives ahead of a gap waits up to the gap
 * timeout (5 minutes [Default]) and then goes to the exception queue (exception.Raised), without
 * blocking other aggregates.
 */
class OrderedInboxTest {

    private static final String SCHEMA = "ordered_svc";
    private static final String CONSUMER = "collections";
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000012aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000012bb");
    private static final Instant START = Instant.parse("2026-12-01T10:00:00Z");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String RAISED_SCHEMA = OutboxTestSupport.ID_PREFIX + "smss-chassis/events/ExceptionRaised.json";
    private static final AtomicReference<Instant> TIME = new AtomicReference<>(START);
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
    private static DataSource ds;
    private static JdbcTemplate jdbc;
    private static OrderedInbox inbox;
    private final List<String> handled = Collections.synchronizedList(new ArrayList<>());
    private final Consumer<EventEnvelope> handler = e -> handled.add(e.aggregateId() + "#" + e.aggregateSeq());

    @BeforeAll
    static void schema() {
        pg = RlsTestHarness.shared();
        String role = pg.createServiceSchema(SCHEMA);
        pg.execute(role, OutboxTables.migrationSql(SCHEMA) + ExceptionTables.migrationSql(SCHEMA)
                + InboxTables.migrationSql(SCHEMA)
                + InboxTables.orderingMigrationSql(SCHEMA)
                + InboxTables.orderingMigrationSql(SCHEMA)); // repeatable
        ds = TenantDataSource.wrap(pg.serviceDataSource(role));
        jdbc = new JdbcTemplate(ds);
        ExceptionPublisher exceptions = ExceptionPublisher.outbox(ds,
                OutboxPublisher.jdbc(ds, CONSUMER, CLOCK, JSON, () -> null), CONSUMER, CLOCK);
        inbox = OrderedInbox.jdbc(ds, new DataSourceTransactionManager(ds), CLOCK, exceptions,
                GapPolicy.withDefaultTimeout(ExceptionSeverity.OPERATIONAL, "OPERATIONS_SUPPORT", Duration.ofHours(4)));
    }

    @BeforeEach
    void resetClock() {
        TIME.set(START);
    }

    private static EventEnvelope event(UUID mfiId, String aggregateId, long seq) {
        return new EventEnvelope(UUID.randomUUID(), "loan.RepaymentAllocated", 1, mfiId, "loan-servicing",
                aggregateId, seq, START, null, null, JSON.valueToTree(Map.of("seq", seq)));
    }

    private static String aggregate() {
        return UUID.randomUUID().toString();
    }

    private static List<JsonNode> raisedGapExceptions(UUID mfiId, UUID eventId) {
        return TenantContext.callAs(mfiId, () -> jdbc.queryForList(
                "SELECT aggregate_id FROM outbox WHERE event_type = 'exception.Raised'"
                        + " AND payload -> 'source_record' ->> 'id' = ?", String.class, eventId.toString())
                .stream().flatMap(id -> OutboxTestSupport.envelopes(ds, id).stream()).map(JSON::readTree).toList());
    }

    @Test
    void OI17_inOrderEventsAreProcessedAtOnce() {
        String loan = aggregate();
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 1), handler));
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 2), handler));
        assertEquals(List.of(loan + "#1", loan + "#2"), handled);
    }

    @Test
    void OI17_aGapThatFillsInsideTheTimeoutIsProcessedInOrder() {
        String loan = aggregate();
        inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 1), handler);
        EventEnvelope third = event(MFI_A, loan, 3);
        EventEnvelope fourth = event(MFI_A, loan, 4);
        assertEquals(Delivery.PARKED, inbox.handleInOrder(CONSUMER, third, handler));
        assertEquals(Delivery.PARKED, inbox.handleInOrder(CONSUMER, fourth, handler));
        assertEquals(Delivery.DUPLICATE, inbox.handleInOrder(CONSUMER, third, handler), "a held event is in the inbox");
        assertEquals(List.of(loan + "#1"), handled);

        TIME.set(START.plus(Duration.ofMinutes(4)));
        inbox.escalateExpiredGaps();
        assertEquals(List.of(), raisedGapExceptions(MFI_A, third.eventId()), "still inside the gap timeout");

        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 2), handler));
        assertEquals(List.of(loan + "#1", loan + "#2", loan + "#3", loan + "#4"), handled);
        assertEquals(List.of(), raisedGapExceptions(MFI_A, third.eventId()));

        TIME.set(START.plus(Duration.ofHours(1)));
        inbox.escalateExpiredGaps();
        assertEquals(List.of(), raisedGapExceptions(MFI_A, fourth.eventId()), "nothing of this aggregate is held any more");
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 5), handler));
    }

    @Test
    void OI17_aGapThatDoesNotFillInTimeRaisesAnExceptionOnce() {
        String loan = aggregate();
        inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 1), handler);
        EventEnvelope third = event(MFI_A, loan, 3);
        assertEquals(Delivery.PARKED, inbox.handleInOrder(CONSUMER, third, handler));

        TIME.set(START.plus(GapPolicy.DEFAULT_GAP_TIMEOUT).plusSeconds(1));
        // Other tests' held events may expire in the same sweep: count only this one's.
        assertTrue(new InboxGapEscalationJob(inbox).run() >= 1);
        assertEquals(0, inbox.escalateExpiredGaps(), "escalated once");

        List<JsonNode> events = raisedGapExceptions(MFI_A, third.eventId());
        assertEquals(1, events.size());
        JsonNode raised = events.getFirst();
        assertEquals(List.of(), OutboxTestSupport.schemaErrors(RAISED_SCHEMA, raised.toString()));
        assertEquals(MFI_A.toString(), raised.get("mfi_id").asString());
        JsonNode p = raised.get("payload");
        assertEquals(GapPolicy.GAP_EXCEPTION_TYPE, p.get("type").asString());
        assertEquals("operational", p.get("severity").asString());
        assertEquals(CONSUMER, p.get("source_service").asString());
        assertEquals("event", p.get("source_record").get("type").asString());
        assertEquals("OPERATIONS_SUPPORT", p.get("owner_role").asString());
        assertEquals("PT4H", p.get("sla").asString());
        assertEquals(List.of(loan + "#1"), handled, "the held event is not processed out of order");
        assertEquals(List.of(), raisedGapExceptions(MFI_B, third.eventId()), "RLS");

        // The missing event arrives late: the held one follows in order and its exception is resolved.
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 2), handler));
        assertEquals(List.of(loan + "#1", loan + "#2", loan + "#3"), handled);
        String exceptionId = raised.get("aggregate_id").asString();
        List<String> types = TenantContext.callAs(MFI_A, () -> OutboxTestSupport.envelopes(ds, exceptionId).stream()
                .map(e -> JSON.readTree(e).get("event_type").asString()).toList());
        assertEquals(List.of("exception.Raised", "exception.Resolved"), types);
    }

    @Test
    void OI17_aHeldEventDoesNotBlockOtherAggregates() {
        String blocked = aggregate();
        String other = aggregate();
        inbox.handleInOrder(CONSUMER, event(MFI_A, blocked, 1), handler);
        assertEquals(Delivery.PARKED, inbox.handleInOrder(CONSUMER, event(MFI_A, blocked, 3), handler));
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, other, 1), handler));
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_B, blocked, 1), handler),
                "the same aggregate id of another MFI is another stream");
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, other, 2), handler));
        assertEquals(List.of(blocked + "#1", other + "#1", blocked + "#1", other + "#2"), handled);
    }

    @Test
    void OI17_theFirstEventSeenOfAnAggregateMustBeSequenceOne() {
        String loan = aggregate();
        assertEquals(Delivery.PARKED, inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 2), handler));
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 1), handler));
        assertEquals(List.of(loan + "#1", loan + "#2"), handled);
    }

    @Test
    void OI17_aStaleEventIsNotProcessedAndRaisesAnException() {
        String loan = aggregate();
        inbox.handleInOrder(CONSUMER, event(MFI_A, loan, 1), handler);
        EventEnvelope stale = event(MFI_A, loan, 1);
        assertEquals(Delivery.STALE, inbox.handleInOrder(CONSUMER, stale, handler));
        assertEquals(List.of(loan + "#1"), handled);
        List<JsonNode> raised = raisedGapExceptions(MFI_A, stale.eventId());
        assertEquals(1, raised.size());
        assertEquals(GapPolicy.STALE_EXCEPTION_TYPE, raised.getFirst().get("payload").get("type").asString());
    }

    @Test
    void OI17_aFailingHandlerRollsBackSoTheRelayRetries() {
        String loan = aggregate();
        EventEnvelope first = event(MFI_A, loan, 1);
        assertThrows(IllegalStateException.class, () -> inbox.handleInOrder(CONSUMER, first, e -> {
            throw new IllegalStateException("boom");
        }));
        assertEquals(Delivery.PROCESSED, inbox.handleInOrder(CONSUMER, first, handler));
        assertEquals(List.of(loan + "#1"), handled);
    }

    @Test
    void OI17_handleInOrderRefusesAnOuterTransaction() {
        org.springframework.transaction.support.TransactionTemplate tx =
                new org.springframework.transaction.support.TransactionTemplate(new DataSourceTransactionManager(ds));
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(
                s -> inbox.handleInOrder(CONSUMER, event(MFI_A, aggregate(), 1), handler)));
        assertThrows(IllegalStateException.class,
                () -> TenantContext.runAs(MFI_A, () -> inbox.escalateExpiredGaps()), "the sweep runs without tenant");
    }

    @Test
    void OI17_eventsEndpointHoldsOutOfOrderEventsAndAnswers204() {
        EventsEndpoint endpoint = new EventsEndpoint(inbox, CONSUMER);
        CallerIdentity relay = new CallerIdentity("service-account-cdc-relay", EventsEndpoint.RELAY_CLIENT_ID, Set.of(), null);
        String loan = aggregate();
        ResponseEntity<Void> held = endpoint.receive(relay, JSON.valueToTree(event(MFI_A, loan, 2).toWireMap()), handler);
        assertEquals(204, held.getStatusCode().value());
        assertEquals(List.of(), handled);
        endpoint.receive(relay, JSON.valueToTree(event(MFI_A, loan, 1).toWireMap()), handler);
        assertEquals(List.of(loan + "#1", loan + "#2"), handled);
    }

    @Test
    void OI17_orderingTablesAreTenantScoped() {
        pg.assertTenantScoped(SCHEMA, InboxTables.AGGREGATE_SEQ);
        pg.assertTenantScoped(SCHEMA, InboxTables.PARKED);
    }

    @Test
    void OI17_gapPolicyRefusesNonPositiveDurations() {
        assertThrows(IllegalArgumentException.class, () -> new GapPolicy(Duration.ZERO, ExceptionSeverity.OPERATIONAL,
                "OPS", Duration.ofHours(1)));
        assertThrows(IllegalArgumentException.class, () -> new GapPolicy(Duration.ofMinutes(1),
                ExceptionSeverity.OPERATIONAL, "OPS", Duration.ofSeconds(-1)));
        assertEquals(Duration.ofMinutes(5), GapPolicy.DEFAULT_GAP_TIMEOUT);
    }
}
