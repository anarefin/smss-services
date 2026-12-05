package com.smss.chassis.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smss.chassis.auth.CallerIdentity;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.json.SmssJsonModule;
import com.smss.chassis.problem.ProblemAdvice;
import com.smss.chassis.tenant.GlobalTableRegistry;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.testing.RlsTestHarness;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * smss-chassis#05 on real PostgreSQL with RLS on: a consumer's {@code POST /events} records the
 * event_id in its inbox and runs the handler in one transaction (§17.1, §18.3, D-30), a redelivery
 * is a 2xx no-op, a handler failure rolls the inbox row back and answers non-2xx, and only the
 * relay's service token is accepted.
 */
class InboxTest {

    private static final String SCHEMA = "inbox_svc";
    private static final String CONSUMER = "collections";
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000005aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000005bb");
    private static final Instant NOW = Instant.parse("2026-12-05T08:00:00.123456Z");
    private static final JsonMapper JSON = JsonMapper.builder().addModule(new SmssJsonModule()).build();

    private static RlsTestHarness pg;
    private static String role;
    private static DataSource ds;
    private static JdbcTemplate jdbc;
    private static InboxGuard guard;

    @BeforeAll
    static void schema() {
        pg = RlsTestHarness.shared();
        role = pg.createServiceSchema(SCHEMA);
        // The consumer's own Flyway migrations: an entity table its handler writes, plus the chassis inbox.
        pg.execute(role, "CREATE TABLE note (id uuid PRIMARY KEY, event_id uuid NOT NULL, text text NOT NULL);"
                + TenantDataSource.rlsMigrationSql(SCHEMA, "note")
                + InboxTables.migrationSql(SCHEMA)
                + InboxTables.migrationSql(SCHEMA)); // repeatable
        ds = TenantDataSource.wrap(pg.serviceDataSource(role));
        jdbc = new JdbcTemplate(ds);
        guard = InboxGuard.jdbc(ds, new DataSourceTransactionManager(ds), SmssClock.fixed(NOW, SmssClock.EAT));
    }

    // ---- helpers: the consumer's service and controller ----

    /** The consumer's @Service: writes a note for the event under the current tenant. */
    private static final Consumer<EventEnvelope> SAVE_NOTE = e -> jdbc.update(
            "INSERT INTO note (id, mfi_id, event_id, text) VALUES (?, ?, ?, ?)",
            UUID.randomUUID(), TenantContext.require(), e.eventId(), ((JsonNode) e.payload()).path("text").asString());

    private static EventEnvelope envelope(UUID mfiId, String text) {
        return new EventEnvelope(UUID.randomUUID(), "loan.RepaymentAllocated", 1, mfiId, "loan-servicing",
                UUID.randomUUID().toString(), 1, NOW, null, "ptx-1", JSON.valueToTree(Map.of("text", text)));
    }

    private static Map<String, Object> wire(UUID mfiId, Map<String, Object> payload) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("event_id", UUID.randomUUID().toString());
        m.put("event_type", "loan.RepaymentAllocated");
        m.put("event_version", 1);
        m.put("mfi_id", mfiId.toString());
        m.put("source", "loan-servicing");
        m.put("aggregate_id", UUID.randomUUID().toString());
        m.put("aggregate_seq", 42);
        m.put("occurred_at", "2026-12-04T07:15:00Z");
        m.put("value_date", "2026-12-03");
        m.put("correlation_id", "ptx-9");
        m.put("payload", payload);
        return m;
    }

    private static long count(UUID mfiId, String sql, Object... args) {
        return TenantContext.callAs(mfiId, () -> jdbc.queryForObject(sql, Long.class, args));
    }

    private static long inboxRows(UUID mfiId, UUID eventId) {
        return count(mfiId, "SELECT count(*) FROM inbox WHERE consumer = ? AND event_id = ?", CONSUMER, eventId);
    }

    private static long notes(UUID mfiId, UUID eventId) {
        return count(mfiId, "SELECT count(*) FROM note WHERE event_id = ?", eventId);
    }

    /** What a consumer writes: a controller delegating to the chassis endpoint helper. */
    @RestController
    static class EventsController {
        private final EventsEndpoint endpoint = new EventsEndpoint(guard, CONSUMER);
        final List<EventEnvelope> handled = Collections.synchronizedList(new ArrayList<>());
        volatile boolean fail;

        /** Stand-in for smss-chassis#08's verified caller: built from test headers. */
        @PostMapping("/events")
        ResponseEntity<Void> events(@RequestHeader(name = "X-Client", required = false) String client,
                @RequestHeader(name = "X-Mfi", required = false) String mfi, @RequestBody JsonNode body) {
            CallerIdentity caller = client == null ? null
                    : new CallerIdentity("service-account-" + client, client, Set.of(), mfi == null ? null : UUID.fromString(mfi));
            return endpoint.receive(caller, body, e -> {
                SAVE_NOTE.accept(e);
                handled.add(e);
                if (fail) {
                    throw new IllegalStateException("handler failed after writing");
                }
            });
        }
    }

    @RestControllerAdvice
    static class Advice extends ProblemAdvice {
    }

    private static MockMvc mvc(EventsController controller) {
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new Advice())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JSON))
                .build();
    }

    private static org.springframework.test.web.servlet.ResultActions deliver(MockMvc mvc, String client, Object body)
            throws Exception {
        var request = post("/events").contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body));
        if (client != null) {
            request.header("X-Client", client);
        }
        return mvc.perform(request);
    }

    // ---- AC 1: inbox row and handler in one transaction ----

    @Test
    void CH05_firstDeliveryRecordsTheInboxRowAndRunsTheHandlerInOneTransaction() {
        EventEnvelope event = envelope(MFI_A, "first");
        List<String> seenInHandler = new ArrayList<>();
        boolean ran = guard.handleOnce(CONSUMER, event, e -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive(), "handler runs in a transaction");
            assertEquals(MFI_A, TenantContext.require(), "tenant comes from the envelope's mfi_id");
            // The inbox row is already written, in the same (uncommitted) transaction as the handler.
            seenInHandler.add(jdbc.queryForObject("SELECT consumer FROM inbox WHERE event_id = ?", String.class, e.eventId()));
            SAVE_NOTE.accept(e);
        });

        assertTrue(ran);
        assertEquals(List.of(CONSUMER), seenInHandler);
        assertFalse(TenantContext.current().isPresent(), "tenant restored after the call");
        Map<String, Object> row = TenantContext.callAs(MFI_A, () -> jdbc.queryForMap(
                "SELECT consumer, event_id, processed_at, mfi_id FROM inbox WHERE event_id = ?", event.eventId()));
        assertEquals(CONSUMER, row.get("consumer"));
        assertEquals(event.eventId(), row.get("event_id"));
        assertEquals(MFI_A, row.get("mfi_id"));
        assertEquals(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).toInstant(),
                ((java.sql.Timestamp) row.get("processed_at")).toInstant(), "processed_at from the chassis clock");
        assertEquals(1, notes(MFI_A, event.eventId()));
    }

    @Test
    void CH05_endpointAnswers2xxOnlyAfterTheInboxRowIsCommitted() throws Exception {
        EventsController controller = new EventsController();
        Map<String, Object> body = wire(MFI_A, Map.of("text", "via endpoint"));
        UUID eventId = UUID.fromString((String) body.get("event_id"));

        deliver(mvc(controller), EventsEndpoint.RELAY_CLIENT_ID, body).andExpect(status().isNoContent());

        // Visible from another connection: committed before the response.
        assertEquals(1, inboxRows(MFI_A, eventId));
        assertEquals(1, notes(MFI_A, eventId));
        EventEnvelope handled = controller.handled.getFirst();
        assertEquals(MFI_A, handled.mfiId());
        assertEquals(42, handled.aggregateSeq());
        assertEquals("ptx-9", handled.correlationId());
        assertEquals(java.time.LocalDate.parse("2026-12-03"), handled.valueDate());
    }

    @Test
    void CH05_handleOnceInsideACallerTransactionIsRefused() {
        TransactionTemplate outer = new TransactionTemplate(new DataSourceTransactionManager(ds));
        EventEnvelope event = envelope(MFI_A, "nested");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> outer.executeWithoutResult(
                s -> guard.handleOnce(CONSUMER, event, SAVE_NOTE)));
        assertTrue(e.getMessage().contains("commit"), e.getMessage());
        assertEquals(0, inboxRows(MFI_A, event.eventId()));
    }

    @Test
    void CH05_aTransactionManagerOnAnotherDataSourceIsRefused() {
        DataSource other = TenantDataSource.wrap(pg.serviceDataSource(role));
        InboxGuard misconfigured = InboxGuard.jdbc(ds, new DataSourceTransactionManager(other), SmssClock.system());
        EventEnvelope event = envelope(MFI_A, "wrong tm");
        assertThrows(IllegalStateException.class, () -> misconfigured.handleOnce(CONSUMER, event, SAVE_NOTE));
        assertEquals(0, inboxRows(MFI_A, event.eventId()));
    }

    // ---- AC 2: redelivery is a no-op that still returns 2xx ----

    @Test
    void CH05_redeliveryOfTheSameEventIdIsANoOp() {
        EventEnvelope event = envelope(MFI_A, "once");
        AtomicInteger runs = new AtomicInteger();
        Consumer<EventEnvelope> handler = e -> {
            runs.incrementAndGet();
            SAVE_NOTE.accept(e);
        };
        assertTrue(guard.handleOnce(CONSUMER, event, handler));
        assertFalse(guard.handleOnce(CONSUMER, event, handler));
        assertEquals(1, runs.get());
        assertEquals(1, inboxRows(MFI_A, event.eventId()));
        assertEquals(1, notes(MFI_A, event.eventId()));

        // Another consumer of the same event has its own inbox entry.
        assertTrue(guard.handleOnce("finance", event, e -> runs.incrementAndGet()));
        assertEquals(2, runs.get());
    }

    @Test
    void CH05_redeliveryThroughTheEndpointStillAnswers2xx() throws Exception {
        EventsController controller = new EventsController();
        MockMvc mvc = mvc(controller);
        Map<String, Object> body = wire(MFI_A, Map.of("text", "twice"));
        UUID eventId = UUID.fromString((String) body.get("event_id"));

        deliver(mvc, EventsEndpoint.RELAY_CLIENT_ID, body).andExpect(status().isNoContent());
        deliver(mvc, EventsEndpoint.RELAY_CLIENT_ID, body).andExpect(status().isNoContent());

        assertEquals(1, controller.handled.size());
        assertEquals(1, notes(MFI_A, eventId));
    }

    @Test
    void CH05_concurrentDeliveriesOfOneEventRunTheHandlerOnce() throws Exception {
        EventEnvelope event = envelope(MFI_B, "race");
        AtomicInteger runs = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> delivery = () -> {
            start.await();
            return guard.handleOnce(CONSUMER, event, e -> {
                runs.incrementAndGet();
                SAVE_NOTE.accept(e);
            });
        };
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                results.add(pool.submit(delivery));
            }
            start.countDown();
            long ran = 0;
            for (Future<Boolean> f : results) {
                ran += f.get(30, TimeUnit.SECONDS) ? 1 : 0;
            }
            assertEquals(1, ran);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, runs.get());
        assertEquals(1, notes(MFI_B, event.eventId()));
    }

    // ---- AC 3: handler failure rolls back and answers non-2xx ----

    @Test
    void CH05_handlerFailureRollsBackTheInboxRowSoTheRetryRuns() {
        EventEnvelope event = envelope(MFI_A, "fails");
        assertThrows(IllegalStateException.class, () -> guard.handleOnce(CONSUMER, event, e -> {
            SAVE_NOTE.accept(e);
            throw new IllegalStateException("handler failed");
        }));
        assertEquals(0, inboxRows(MFI_A, event.eventId()));
        assertEquals(0, notes(MFI_A, event.eventId()));

        assertTrue(guard.handleOnce(CONSUMER, event, SAVE_NOTE), "the relay's retry runs the handler");
        assertEquals(1, inboxRows(MFI_A, event.eventId()));
    }

    @Test
    void CH05_handlerFailureThroughTheEndpointAnswersNon2xx() throws Exception {
        EventsController controller = new EventsController();
        controller.fail = true;
        MockMvc mvc = mvc(controller);
        Map<String, Object> body = wire(MFI_A, Map.of("text", "boom"));
        UUID eventId = UUID.fromString((String) body.get("event_id"));

        deliver(mvc, EventsEndpoint.RELAY_CLIENT_ID, body)
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        assertEquals(0, inboxRows(MFI_A, eventId));
        assertEquals(0, notes(MFI_A, eventId));

        controller.fail = false;
        deliver(mvc, EventsEndpoint.RELAY_CLIENT_ID, body).andExpect(status().isNoContent());
        assertEquals(1, inboxRows(MFI_A, eventId));
    }

    // ---- AC 4: only the relay's service JWT ----

    @Test
    void CH05_onlyTheRelayServiceTokenIsAccepted() throws Exception {
        EventsController controller = new EventsController();
        MockMvc mvc = mvc(controller);
        Map<String, Object> body = wire(MFI_A, Map.of("text", "intruder"));
        UUID eventId = UUID.fromString((String) body.get("event_id"));

        deliver(mvc, null, body).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        deliver(mvc, "loan-servicing", body).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        // A token of the relay client that carries a tenant is not the relay's service-account token.
        mvc.perform(post("/events").contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body))
                        .header("X-Client", EventsEndpoint.RELAY_CLIENT_ID).header("X-Mfi", MFI_A.toString()))
                .andExpect(status().isForbidden());

        assertTrue(controller.handled.isEmpty());
        assertEquals(0, inboxRows(MFI_A, eventId));
    }

    @Test
    void CH05_theRelayClientIdIsConfigurable() throws Exception {
        EventsEndpoint endpoint = new EventsEndpoint(guard, CONSUMER, "relay-2");
        EventEnvelope event = envelope(MFI_A, "configured");
        JsonNode body = JSON.valueToTree(event.toWireMap());
        assertEquals(204, endpoint.receive(new CallerIdentity("s", "relay-2", Set.of(), null), body, SAVE_NOTE)
                .getStatusCode().value());
        assertThrows(com.smss.chassis.problem.ApiProblemException.class, () -> endpoint.receive(
                new CallerIdentity("s", EventsEndpoint.RELAY_CLIENT_ID, Set.of(), null), body, SAVE_NOTE));
    }

    // ---- AC 5: inbox table tenant-scoped ----

    @Test
    void CH05_inboxTableHasMfiIdNotNullAndForcedRls() {
        pg.assertTenantScoped(SCHEMA, InboxTables.INBOX);
        pg.assertSchemaCompliant(SCHEMA, GlobalTableRegistry.of());
        pg.assertIsolated(role, SCHEMA + "." + InboxTables.INBOX,
                "INSERT INTO inbox_svc.inbox (mfi_id, consumer, event_id, processed_at) VALUES (?, 'collections', gen_random_uuid(), now())");
    }

    @Test
    void CH05_anEnvelopeForAnotherTenantIsInvisibleToThisTenant() {
        EventEnvelope event = envelope(MFI_B, "tenant b");
        assertTrue(guard.handleOnce(CONSUMER, event, SAVE_NOTE));
        assertEquals(1, inboxRows(MFI_B, event.eventId()));
        assertEquals(0, inboxRows(MFI_A, event.eventId()));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM inbox", Long.class), "no tenant: zero rows");
    }

    // ---- AC 6: unknown fields are ignored; malformed envelopes are refused ----

    @Test
    void CH05_unknownPayloadAndEnvelopeFieldsAreIgnored() throws Exception {
        EventsController controller = new EventsController();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("text", "known");
        payload.put("added_in_a_later_minor", Map.of("nested", List.of(1, 2)));
        Map<String, Object> body = wire(MFI_A, payload);
        body.put("added_envelope_field", "x");
        UUID eventId = UUID.fromString((String) body.get("event_id"));

        deliver(mvc(controller), EventsEndpoint.RELAY_CLIENT_ID, body).andExpect(status().isNoContent());

        assertEquals(1, notes(MFI_A, eventId));
        JsonNode handledPayload = (JsonNode) controller.handled.getFirst().payload();
        assertEquals("known", handledPayload.path("text").asString());
    }

    @Test
    void CH05_aMalformedEnvelopeIsRefusedWithValidationFailed() throws Exception {
        EventsController controller = new EventsController();
        MockMvc mvc = mvc(controller);
        List<Map<String, Object>> bad = new ArrayList<>();
        for (String field : List.of("event_id", "event_type", "mfi_id", "occurred_at", "payload", "aggregate_seq",
                "value_date", "correlation_id")) {
            Map<String, Object> missing = wire(MFI_A, Map.of());
            missing.remove(field);
            bad.add(missing);
        }
        bad.add(with("event_id", "not-a-uuid"));
        bad.add(with("mfi_id", 42));
        bad.add(with("event_type", "lowercase"));
        bad.add(with("event_version", 0));
        bad.add(with("event_version", "1"));
        bad.add(with("aggregate_seq", -1));
        bad.add(with("aggregate_seq", 1.5));
        bad.add(with("occurred_at", "yesterday"));
        bad.add(with("value_date", "2026-13-01"));
        bad.add(with("correlation_id", 7));
        bad.add(with("payload", List.of()));
        bad.add(with("source", "Loan_Servicing"));
        for (Map<String, Object> body : bad) {
            deliver(mvc, EventsEndpoint.RELAY_CLIENT_ID, body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        deliver(mvc, EventsEndpoint.RELAY_CLIENT_ID, List.of()).andExpect(status().isBadRequest());
        assertTrue(controller.handled.isEmpty());
    }

    @Test
    void CH05_nullableEnvelopeFieldsMayBeNull() throws Exception {
        EventsController controller = new EventsController();
        Map<String, Object> body = wire(MFI_A, Map.of("text", "nulls"));
        body.put("value_date", null);
        body.put("correlation_id", null);
        deliver(mvc(controller), EventsEndpoint.RELAY_CLIENT_ID, body).andExpect(status().isNoContent());
        EventEnvelope handled = controller.handled.getFirst();
        assertEquals(null, handled.valueDate());
        assertEquals(null, handled.correlationId());
    }

    private static Map<String, Object> with(String field, Object value) {
        Map<String, Object> m = wire(MFI_A, Map.of());
        m.put(field, value);
        return m;
    }
}
