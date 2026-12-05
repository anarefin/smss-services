package com.smss.chassis.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.event.EventTypes;
import com.smss.chassis.tenant.GlobalTableRegistry;
import com.smss.chassis.tenant.MissingTenantException;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.testing.OutboxTestSupport;
import com.smss.chassis.testing.RlsTestHarness;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * smss-chassis#04 on real PostgreSQL with RLS on: the transactional outbox (D-30) writes the full
 * §18.3 envelope in the caller's transaction, numbers events per aggregate without gaps, and the
 * retention job (decision proposal G6) deletes only rows past retention.
 */
class OutboxPublisherTest {

    private static final String SCHEMA = "outbox_svc";
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000004aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000004bb");
    private static final Instant NOW = Instant.parse("2026-12-04T07:15:00.123456789Z");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static RlsTestHarness pg;
    private static String role;
    private static DataSource ds;
    private static TransactionTemplate tx;
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void schema() {
        pg = RlsTestHarness.shared();
        role = pg.createServiceSchema(SCHEMA);
        // The service's own Flyway migrations: an entity table plus the chassis outbox tables.
        pg.execute(role, "CREATE TABLE loan (id uuid PRIMARY KEY, name text NOT NULL);"
                + TenantDataSource.rlsMigrationSql(SCHEMA, "loan")
                + OutboxTables.migrationSql(SCHEMA)
                + OutboxTables.migrationSql(SCHEMA)); // repeatable
        ds = TenantDataSource.wrap(pg.serviceDataSource(role));
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        jdbc = new JdbcTemplate(ds);
    }

    private static OutboxPublisher publisher(SmssClock clock) {
        return OutboxPublisher.jdbc(ds, "loan-servicing", clock, JSON, () -> "ptx-123");
    }

    private static OutboxPublisher publisher() {
        return publisher(SmssClock.fixed(NOW, SmssClock.EAT));
    }

    private static OutboxMessage loanEvent(String loanId, Object payload) {
        return new OutboxMessage("loan.RepaymentAllocated", 1, "loan", loanId, LocalDate.parse("2026-12-03"), payload);
    }

    /** The service code under test: save the entity and the outbox row in one transaction. */
    private static EventEnvelope saveLoan(OutboxPublisher publisher, UUID loanId, String name) {
        jdbc.update("INSERT INTO loan (id, mfi_id, name) VALUES (?, ?, ?)", loanId, TenantContext.require(), name);
        return publisher.publish(loanEvent(loanId.toString(), Map.of("name", name)));
    }

    private static long countAs(UUID mfiId, String sql, Object... args) {
        return TenantContext.callAs(mfiId, () -> jdbc.queryForObject(sql, Long.class, args));
    }

    // ---- AC 1: outside a transaction ----

    @Test
    void CH04_publishingOutsideAnActiveTransactionIsRefused() {
        OutboxPublisher publisher = publisher();
        String loanId = UUID.randomUUID().toString();
        TenantContext.runAs(MFI_A, () -> {
            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> publisher.publish(loanEvent(loanId, Map.of())));
            assertTrue(e.getMessage().contains("transaction"), e.getMessage());

            // A transaction on another DataSource does not count: the row would not join it.
            DataSource other = TenantDataSource.wrap(pg.serviceDataSource(role));
            TransactionTemplate otherTx = new TransactionTemplate(new DataSourceTransactionManager(other));
            assertThrows(IllegalStateException.class,
                    () -> otherTx.executeWithoutResult(s -> publisher.publish(loanEvent(loanId, Map.of()))));
        });
        assertEquals(0, countAs(MFI_A, "SELECT count(*) FROM outbox WHERE aggregate_id = ?", loanId));
    }

    @Test
    void CH04_publishingWithoutTenantIsRefused() {
        assertThrows(MissingTenantException.class, () -> tx.executeWithoutResult(
                s -> publisher().publish(loanEvent(UUID.randomUUID().toString(), Map.of()))));
    }

    // ---- AC 2: commit or roll back together ----

    @Test
    void CH04_entityAndOutboxRowCommitTogether() {
        UUID loanId = UUID.randomUUID();
        TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(s -> saveLoan(publisher(), loanId, "committed")));
        assertEquals(1, countAs(MFI_A, "SELECT count(*) FROM loan WHERE id = ?", loanId));
        assertEquals(1, countAs(MFI_A, "SELECT count(*) FROM outbox WHERE aggregate_id = ?", loanId.toString()));
    }

    @Test
    void CH04_entityAndOutboxRowRollBackTogether() {
        UUID loanId = UUID.randomUUID();
        TenantContext.runAs(MFI_A, () -> assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> {
            saveLoan(publisher(), loanId, "rolled-back");
            throw new IllegalStateException("business failure after the outbox write");
        })));
        assertEquals(0, countAs(MFI_A, "SELECT count(*) FROM loan WHERE id = ?", loanId));
        assertEquals(0, countAs(MFI_A, "SELECT count(*) FROM outbox WHERE aggregate_id = ?", loanId.toString()));

        // A failing outbox write (payload not a JSON object) rolls the entity back too.
        UUID loan2 = UUID.randomUUID();
        TenantContext.runAs(MFI_A, () -> assertThrows(IllegalArgumentException.class, () -> tx.executeWithoutResult(s -> {
            jdbc.update("INSERT INTO loan (id, mfi_id, name) VALUES (?, ?, ?)", loan2, MFI_A, "bad-payload");
            publisher().publish(loanEvent(loan2.toString(), List.of("not", "an", "object")));
        })));
        assertEquals(0, countAs(MFI_A, "SELECT count(*) FROM loan WHERE id = ?", loan2));
    }

    // ---- AC 3: aggregate_seq ----

    @Test
    void CH04_aggregateSeqStartsAtOneAndIsPerAggregate() {
        String loan1 = UUID.randomUUID().toString();
        String loan2 = UUID.randomUUID().toString();
        List<Long> seqs = TenantContext.callAs(MFI_A, () -> tx.execute(s -> List.of(
                publisher().publish(loanEvent(loan1, Map.of())).aggregateSeq(),
                publisher().publish(loanEvent(loan1, Map.of())).aggregateSeq(),
                publisher().publish(loanEvent(loan2, Map.of())).aggregateSeq(),
                publisher().publish(loanEvent(loan1, Map.of())).aggregateSeq())));
        assertEquals(List.of(1L, 2L, 1L, 3L), seqs);
        // Another MFI numbers its own events independently.
        long otherMfi = TenantContext.callAs(MFI_B, () -> tx.execute(
                s -> publisher().publish(loanEvent(loan1, Map.of())).aggregateSeq()));
        assertEquals(1L, otherMfi);
        assertThrows(IllegalArgumentException.class, () -> TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(
                s -> publisher().publish(new OutboxMessage("loan.RepaymentAllocated", 1, "loan", loan1, 7, null, Map.of())))),
                "the caller cannot choose aggregate_seq");
    }

    @Test
    void CH04_aggregateSeqIncreasesByOneWithNoGapsUnderConcurrentWriters() throws Exception {
        String loanId = UUID.randomUUID().toString();
        int writers = 8;
        int perWriter = 15;
        AtomicInteger attempt = new AtomicInteger();
        AtomicLong committed = new AtomicLong();
        List<Long> returned = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(writers);
        try {
            List<Callable<Void>> jobs = new ArrayList<>();
            for (int w = 0; w < writers; w++) {
                jobs.add(() -> {
                    for (int i = 0; i < perWriter; i++) {
                        boolean rollBack = attempt.incrementAndGet() % 4 == 0;
                        try {
                            long seq = TenantContext.callAs(MFI_A, () -> tx.execute(s -> {
                                long n = publisher().publish(loanEvent(loanId, Map.of("i", 1))).aggregateSeq();
                                if (rollBack) {
                                    s.setRollbackOnly();
                                }
                                return n;
                            }));
                            if (!rollBack) {
                                returned.add(seq);
                                committed.incrementAndGet();
                            }
                        } catch (RuntimeException e) {
                            throw new AssertionError("concurrent publish failed", e);
                        }
                    }
                    return null;
                });
            }
            for (Future<Void> f : pool.invokeAll(jobs)) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }
        List<Long> stored = TenantContext.callAs(MFI_A, () -> jdbc.queryForList(
                "SELECT aggregate_seq FROM outbox WHERE aggregate_id = ? ORDER BY aggregate_seq", Long.class, loanId));
        List<Long> expected = new ArrayList<>();
        for (long i = 1; i <= committed.get(); i++) {
            expected.add(i);
        }
        assertTrue(committed.get() > 0 && committed.get() < (long) writers * perWriter, "some writers rolled back");
        assertEquals(expected, stored, "1..n, each exactly once, no gaps from rolled-back writers");
        List<Long> sortedReturned = new ArrayList<>(returned);
        Collections.sort(sortedReturned);
        assertEquals(expected, sortedReturned, "the envelopes returned match the stored rows");
    }

    // ---- AC 4: event_id, mfi_id, occurred_at ----

    @Test
    void CH04_eventIdIsTimeOrderedMfiIdFromTenantOccurredAtFromChassisClock() {
        String loanId = UUID.randomUUID().toString();
        List<EventEnvelope> events = TenantContext.callAs(MFI_B, () -> tx.execute(s -> {
            List<EventEnvelope> out = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                out.add(publisher().publish(loanEvent(loanId, Map.of("i", i))));
            }
            return out;
        }));
        Instant expectedAt = Instant.parse("2026-12-04T07:15:00.123456Z"); // timestamptz keeps microseconds
        for (int i = 0; i < events.size(); i++) {
            EventEnvelope e = events.get(i);
            assertEquals(7, e.eventId().version(), "UUID v7");
            assertEquals(2, e.eventId().variant());
            assertEquals(NOW.toEpochMilli(), e.eventId().getMostSignificantBits() >>> 16, "v7 timestamp is the clock's");
            assertEquals(MFI_B, e.mfiId());
            assertEquals(expectedAt, e.occurredAt());
            assertEquals("loan-servicing", e.source());
            assertEquals("ptx-123", e.correlationId());
            if (i > 0) {
                assertTrue(e.eventId().toString().compareTo(events.get(i - 1).eventId().toString()) > 0,
                        "event_id increases in publish order");
            }
        }
        // Later clock, later id.
        EventEnvelope later = TenantContext.callAs(MFI_B, () -> tx.execute(s -> publisher(
                SmssClock.fixed(NOW.plusSeconds(1), SmssClock.EAT)).publish(loanEvent(loanId, Map.of()))));
        assertTrue(later.eventId().toString().compareTo(events.getLast().eventId().toString()) > 0);
        assertEquals(NOW.plusSeconds(1).toEpochMilli(), later.eventId().getMostSignificantBits() >>> 16);

        // The stored row is the returned envelope, field for field.
        List<String> rows = TenantContext.callAs(MFI_B, () -> OutboxTestSupport.envelopes(ds, loanId));
        JsonNode first = JSON.readTree(rows.getFirst());
        assertEquals(events.getFirst().eventId().toString(), first.get("event_id").asString());
        assertEquals(MFI_B.toString(), first.get("mfi_id").asString());
        assertEquals("2026-12-04T07:15:00.123456Z", first.get("occurred_at").asString());
        assertEquals("2026-12-03", first.get("value_date").asString());
        assertEquals(1, first.get("aggregate_seq").asLong());
    }

    // ---- AC 5: RLS ----

    @Test
    void CH04_outboxTablesHaveMfiIdNotNullRlsAndForcedRls() {
        pg.assertNoBypassRls(role);
        pg.assertTenantScoped(SCHEMA, OutboxTables.OUTBOX);
        pg.assertTenantScoped(SCHEMA, OutboxTables.AGGREGATE_SEQ);
        pg.assertSchemaCompliant(SCHEMA, GlobalTableRegistry.of());
        pg.assertIsolated(role, SCHEMA + "." + OutboxTables.OUTBOX, """
                INSERT INTO outbox_svc.outbox (id, mfi_id, aggregate_type, aggregate_id, aggregate_seq, event_type,
                    event_version, source, occurred_at, payload)
                VALUES (gen_random_uuid(), ?, 'loan', gen_random_uuid()::text, 1, 'loan.Created', 1, 'loan-servicing',
                    now(), '{}')""");
        pg.assertIsolated(role, SCHEMA + "." + OutboxTables.AGGREGATE_SEQ,
                "INSERT INTO outbox_svc.outbox_aggregate_seq (mfi_id, aggregate_id, last_seq) VALUES (?, gen_random_uuid()::text, 1)");
    }

    @Test
    void CH04_retentionPoliciesNeverWidenATenantSessionNorOpenRowsWithoutTheJobSetting() {
        String loanId = UUID.randomUUID().toString();
        SmssClock old = SmssClock.fixed(NOW.minus(Duration.ofDays(30)), SmssClock.EAT);
        TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(s -> publisher(old).publish(loanEvent(loanId, Map.of()))));
        TenantContext.runAs(MFI_B, () -> tx.executeWithoutResult(s -> publisher(old).publish(loanEvent(loanId, Map.of()))));
        String count = "SELECT count(*) FROM outbox WHERE aggregate_id = ?";
        assertEquals(0, jdbc.queryForObject(count, Long.class, loanId), "no tenant, no job setting: zero rows");
        long seenByA = TenantContext.callAs(MFI_A, () -> tx.execute(s -> {
            jdbc.queryForObject("SELECT set_config('" + OutboxTables.PURGE_BEFORE_SETTING + "', ?, true)", String.class,
                    NOW.toString());
            jdbc.update("DELETE FROM outbox WHERE aggregate_id = ?", loanId);
            return jdbc.queryForObject(count, Long.class, loanId) + countOther(loanId);
        }));
        assertEquals(0, seenByA, "MFI A with the job setting deletes its own row and still sees none of MFI B");
        assertEquals(1, countAs(MFI_B, count, loanId), "MFI B's row survives MFI A's delete");
    }

    private static long countOther(String loanId) {
        return jdbc.queryForObject("SELECT count(*) FROM outbox WHERE aggregate_id = ? AND mfi_id <> ?", Long.class,
                loanId, TenantContext.require());
    }

    // ---- AC 6: payload against the producer's published JSON Schema ----

    @Test
    void CH04_outboxRowValidatesAgainstTheProducersPublishedSchema() {
        String exceptionId = UUID.randomUUID().toString();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("exception_id", exceptionId);
        payload.put("type", "PAYMENT_UNMATCHED");
        payload.put("severity", "financial");
        payload.put("source_service", "loan-servicing");
        payload.put("source_record", Map.of("type", "payment", "id", UUID.randomUUID().toString()));
        payload.put("branch_id", null);
        payload.put("owner_role", "finance-officer");
        payload.put("sla", "PT24H");
        payload.put("detail", "No loan matched the reference");
        Map<String, Object> bad = new LinkedHashMap<>(payload);
        bad.put("severity", "urgent");
        String badId = UUID.randomUUID().toString();

        TenantContext.runAs(MFI_A, () -> tx.executeWithoutResult(s -> {
            publisher().publish(new OutboxMessage(EventTypes.EXCEPTION_RAISED, 1, "exception", exceptionId, null, payload));
            publisher().publish(new OutboxMessage(EventTypes.EXCEPTION_RAISED, 1, "exception", badId, null, bad));
        }));
        String schema = OutboxTestSupport.ID_PREFIX + "smss-chassis/events/ExceptionRaised.json";
        String envelopeSchema = OutboxTestSupport.ID_PREFIX + "smss-chassis/events/EventEnvelope.json";
        String row = TenantContext.callAs(MFI_A, () -> OutboxTestSupport.envelopes(ds, exceptionId)).getFirst();
        assertEquals(List.of(), OutboxTestSupport.schemaErrors(envelopeSchema, row));
        assertEquals(List.of(), OutboxTestSupport.schemaErrors(schema, row));
        assertTrue(JSON.readTree(row).get("value_date").isNull());

        String badRow = TenantContext.callAs(MFI_A, () -> OutboxTestSupport.envelopes(ds, badId)).getFirst();
        assertFalse(OutboxTestSupport.schemaErrors(schema, badRow).isEmpty(), "severity 'urgent' breaks the schema");
    }

    // ---- AC 7: retention job (decision proposal G6) ----

    @Test
    void CH04_retentionJobDeletesOnlyRowsOlderThanRetentionInBatches() {
        // Isolated schema so other tests' rows do not change the counts.
        String schema = "outbox_ret";
        String retRole = pg.createServiceSchema(schema);
        pg.execute(retRole, OutboxTables.migrationSql(schema));
        DataSource retDs = TenantDataSource.wrap(pg.serviceDataSource(retRole));
        TransactionTemplate retTx = new TransactionTemplate(new DataSourceTransactionManager(retDs));
        JdbcTemplate retJdbc = new JdbcTemplate(retDs);
        String loanId = UUID.randomUUID().toString();
        SmssClock eightDaysAgo = SmssClock.fixed(NOW.minus(Duration.ofDays(8)), SmssClock.EAT);
        SmssClock sixDaysAgo = SmssClock.fixed(NOW.minus(Duration.ofDays(6)), SmssClock.EAT);
        for (UUID mfi : List.of(MFI_A, MFI_B)) {
            TenantContext.runAs(mfi, () -> retTx.executeWithoutResult(s -> {
                OutboxPublisher oldP = OutboxPublisher.jdbc(retDs, "loan-servicing", eightDaysAgo, JSON, () -> null);
                OutboxPublisher newP = OutboxPublisher.jdbc(retDs, "loan-servicing", sixDaysAgo, JSON, () -> null);
                for (int i = 0; i < 5; i++) {
                    oldP.publish(loanEvent(loanId, Map.of()));
                }
                newP.publish(loanEvent(loanId, Map.of()));
            }));
        }
        OutboxRetentionJob job = new OutboxRetentionJob(retDs, SmssClock.fixed(NOW, SmssClock.EAT),
                OutboxRetentionJob.DEFAULT_RETENTION, 3);
        assertEquals(Duration.ofDays(7), OutboxRetentionJob.DEFAULT_RETENTION);

        assertThrows(IllegalStateException.class, () -> TenantContext.runAs(MFI_A, job::purge),
                "the job spans every MFI of the schema and refuses a tenant session");
        assertEquals(10, job.purge(), "5 old rows of each MFI, deleted 3 per batch");
        assertEquals(0, job.purge(), "nothing left to delete");
        for (UUID mfi : List.of(MFI_A, MFI_B)) {
            List<Long> left = TenantContext.callAs(mfi, () -> retJdbc.queryForList(
                    "SELECT aggregate_seq FROM outbox ORDER BY aggregate_seq", Long.class));
            assertEquals(List.of(6L), left, "the row inside retention stays");
            // The sequence continues after old rows are deleted.
            long next = TenantContext.callAs(mfi, () -> retTx.execute(s -> OutboxPublisher.jdbc(retDs, "loan-servicing",
                    SmssClock.fixed(NOW, SmssClock.EAT), JSON, () -> null).publish(loanEvent(loanId, Map.of())).aggregateSeq()));
            assertEquals(7L, next);
        }
        assertEquals(0, retJdbc.queryForObject("SELECT count(*) FROM outbox", Long.class),
                "after the job the setting is gone: no tenant sees zero rows again");
        // Only the owning service deletes its outbox: another service's role cannot touch it.
        assertThrows(IllegalStateException.class, () -> pg.execute(retRole, "DELETE FROM outbox_svc.outbox"));
        assertThrows(IllegalArgumentException.class, () -> new OutboxRetentionJob(retDs, SmssClock.system(), Duration.ZERO, 1));
        assertThrows(IllegalArgumentException.class, () -> new OutboxRetentionJob(retDs, SmssClock.system(), Duration.ofDays(1), 0));
    }
}
