package com.smss.chassis.idempotency;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.ByteArrayInputStream;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.json.SmssJsonModule;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemAdvice;
import com.smss.chassis.problem.ProblemCodes;
import com.smss.chassis.problem.ProblemMessages;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.testing.RlsTestHarness;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * smss-chassis#06 on real PostgreSQL with RLS on (§18.1): every state-changing POST/PATCH needs an
 * Idempotency-Key; key + request hash + response are kept per MFI for the configured retention; a
 * replay returns the stored response without running the handler; the same key with another body is
 * 409 IDEMPOTENCY_CONFLICT; concurrent requests with one key run the handler once.
 */
class IdempotencyTest {

    private static final String SCHEMA = "idem_svc";
    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000006aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000006bb");
    // In the past of the database clock: the purge deletes only keys expired by the database's now().
    private static final Instant T0 = Instant.parse("2026-11-01T08:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().addModule(new SmssJsonModule()).build();

    private static RlsTestHarness pg;
    private static String role;
    private static DataSource ds;
    private static final AtomicReference<Instant> NOW = new AtomicReference<>(T0);
    private static final SmssClock CLOCK = new SmssClock() {
        @Override
        public Instant now() {
            return NOW.get();
        }

        @Override
        public ZoneId zone() {
            return EAT;
        }
    };

    private LoanController controller;
    private MockMvc mvc;

    @BeforeAll
    static void schema() {
        pg = RlsTestHarness.shared();
        role = pg.createServiceSchema(SCHEMA);
        pg.execute(role, IdempotencyTables.migrationSql(SCHEMA) + IdempotencyTables.migrationSql(SCHEMA)); // repeatable
        ds = TenantDataSource.wrap(pg.serviceDataSource(role));
    }

    @BeforeEach
    void setUp() {
        NOW.set(T0);
        controller = new LoanController();
        mvc = mvc(IdempotencyStore.jdbc(ds, CLOCK));
    }

    // ---- the service under test: a controller, its advice, a stand-in tenant filter (smss-chassis#08) ----

    @RestController
    static class LoanController {
        final AtomicInteger runs = new AtomicInteger();
        volatile CountDownLatch entered;
        volatile CountDownLatch release;
        volatile boolean fail;

        @PostMapping("/loans")
        ResponseEntity<Map<String, Object>> create(@RequestBody JsonNode body) throws InterruptedException {
            int n = runs.incrementAndGet();
            if (entered != null) {
                entered.countDown();
                release.await(10, TimeUnit.SECONDS);
            }
            if (fail) {
                throw new IllegalStateException("handler failed");
            }
            if (body.path("amount").asString().equals("0.00")) {
                throw new ApiProblemException(422, ProblemCodes.RULE_BLOCKED, "X", 1);
            }
            return ResponseEntity.status(201).body(Map.of("loan_no", n, "amount", body.path("amount").asString()));
        }

        @PatchMapping("/loans/{id}")
        Map<String, Object> update(@PathVariable String id, @RequestBody JsonNode body) {
            return Map.of("loan_no", runs.incrementAndGet(), "id", id);
        }

        @PostMapping("/documents")
        ResponseEntity<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) {
            runs.incrementAndGet();
            return ResponseEntity.status(201).body(Map.of("size", file.getSize()));
        }

        @GetMapping("/loans")
        Map<String, Object> list() {
            return Map.of("loan_no", runs.incrementAndGet());
        }
    }

    @RestControllerAdvice
    static class Advice extends ProblemAdvice {
    }

    /** Stand-in for smss-chassis#08: the tenant from a test header, as the token would give it. */
    static class TestTenantFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String mfi = request.getHeader("X-Mfi");
            if (mfi == null) {
                chain.doFilter(request, response);
                return;
            }
            try {
                TenantContext.runAs(UUID.fromString(mfi), () -> {
                    try {
                        chain.doFilter(request, response);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    } catch (ServletException e) {
                        throw new IllegalStateException(e);
                    }
                });
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
        }
    }

    private MockMvc mvc(IdempotencyStore store) {
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new Advice())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JSON))
                .addFilters(new TestTenantFilter(), new IdempotencyFilter(store, new ProblemMessages(), JSON))
                .build();
    }

    private static MockHttpServletRequestBuilder createLoan(UUID mfi, String key, String amount) {
        MockHttpServletRequestBuilder r = post("/loans").header("X-Mfi", mfi.toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":\"" + amount + "\"}");
        return key == null ? r : r.header(IdempotencyStore.HEADER, key);
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    // ---- AC 1: a state-changing request without an Idempotency-Key is rejected with a stable code ----

    @Test
    void CH06_postWithoutIdempotencyKeyIsRejectedWithAStableProblemCode() throws Exception {
        mvc.perform(createLoan(MFI_A, null, "100.00"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ProblemCodes.IDEMPOTENCY_KEY_REQUIRED))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/loans"))
                .andExpect(jsonPath("$.title").isNotEmpty());
        mvc.perform(patch("/loans/7").header("X-Mfi", MFI_A.toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ProblemCodes.IDEMPOTENCY_KEY_REQUIRED));
        assertEquals(0, controller.runs.get(), "the handler must not run");
    }

    @Test
    void CH06_aKeyThatIsNotAUuidIsRejectedWithTheSameCode() throws Exception {
        mvc.perform(createLoan(MFI_A, "not-a-uuid", "100.00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ProblemCodes.IDEMPOTENCY_KEY_REQUIRED));
        assertEquals(0, controller.runs.get());
    }

    @Test
    void CH06_theProblemFollowsTheCallersLanguage() throws Exception {
        mvc.perform(createLoan(MFI_A, null, "1.00").header("Accept-Language", "sw"))
                .andExpect(jsonPath("$.title").value("Idempotency-Key inahitajika"));
    }

    @Test
    void CH06_readsAreNotFiltered() throws Exception {
        mvc.perform(get("/loans").header("X-Mfi", MFI_A.toString())).andExpect(status().isOk());
        assertEquals(1, controller.runs.get());
    }

    // ---- AC 2: a replay returns the original status and body without running the handler ----

    @Test
    void CH06_replayReturnsTheOriginalStatusAndBodyWithoutRunningTheHandler() throws Exception {
        String key = key();
        MvcResult first = mvc.perform(createLoan(MFI_A, key, "184600.00"))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER))
                .andReturn();
        MvcResult replay = mvc.perform(createLoan(MFI_A, key, "184600.00"))
                .andExpect(status().isCreated())
                .andExpect(header().string(IdempotencyFilter.REPLAYED_HEADER, "true"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();
        assertEquals(1, controller.runs.get(), "the handler ran again on replay");
        assertArrayEquals(first.getResponse().getContentAsByteArray(), replay.getResponse().getContentAsByteArray());
    }

    @Test
    void CH06_aProblemResponseIsReplayedToo() throws Exception {
        String key = key();
        mvc.perform(createLoan(MFI_A, key, "0.00")).andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value(ProblemCodes.RULE_BLOCKED));
        mvc.perform(createLoan(MFI_A, key, "0.00")).andExpect(status().is(422))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ProblemCodes.RULE_BLOCKED));
        assertEquals(1, controller.runs.get());
    }

    @Test
    void CH06_aFailedHandlerIsNotStoredSoTheRetryRuns() throws Exception {
        String key = key();
        controller.fail = true; // the advice turns the exception into 500 INTERNAL_ERROR
        mvc.perform(createLoan(MFI_A, key, "5.00")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(ProblemCodes.INTERNAL_ERROR));
        controller.fail = false;
        mvc.perform(createLoan(MFI_A, key, "5.00")).andExpect(status().isCreated())
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER));
        assertEquals(2, controller.runs.get());
    }

    @Test
    void CH06_anExceptionEscapingTheHandlerIsNotStoredEither() {
        IdempotencyStore store = IdempotencyStore.jdbc(ds, CLOCK);
        UUID key = UUID.randomUUID();
        StoredResponse ok = new StoredResponse(200, null, new byte[0]);
        TenantContext.runAs(MFI_A, () -> {
            assertThrows(IllegalStateException.class, () -> store.runOnce(key, "h", () -> {
                throw new IllegalStateException("boom");
            }));
            assertTrue(store.find(key, "h").isEmpty());
            assertEquals(ok, store.runOnce(key, "h", () -> ok));
            assertEquals(ok, store.runOnce(key, "h", () -> {
                throw new AssertionError("replay ran the handler");
            }));
        });
    }

    // ---- AC 3: same key, different body: 409 IDEMPOTENCY_CONFLICT ----

    @Test
    void CH06_sameKeyWithADifferentBodyIsAnIdempotencyConflict() throws Exception {
        String key = key();
        mvc.perform(createLoan(MFI_A, key, "100.00")).andExpect(status().isCreated());
        mvc.perform(createLoan(MFI_A, key, "200.00"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ProblemCodes.IDEMPOTENCY_CONFLICT))
                .andExpect(jsonPath("$.status").value(409));
        assertEquals(1, controller.runs.get());
    }

    @Test
    void CH06_sameKeyOnAnotherEndpointIsAnIdempotencyConflict() throws Exception {
        String key = key();
        mvc.perform(patch("/loans/1").header("X-Mfi", MFI_A.toString()).header(IdempotencyStore.HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
        mvc.perform(patch("/loans/2").header("X-Mfi", MFI_A.toString()).header(IdempotencyStore.HEADER, key)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ProblemCodes.IDEMPOTENCY_CONFLICT));
    }

    @Test
    void CH06_storeFindAndSaveHonourTheRequestHash() {
        IdempotencyStore store = IdempotencyStore.jdbc(ds, CLOCK);
        UUID key = UUID.randomUUID();
        StoredResponse response = new StoredResponse(201, "application/json", "{\"a\":1}".getBytes());
        TenantContext.runAs(MFI_A, () -> {
            assertTrue(store.find(key, "h1").isEmpty());
            store.save(key, "h1", response);
            store.save(key, "h1", response); // repeat is a no-op
            assertEquals(response, store.find(key, "h1").orElseThrow());
            ApiProblemException conflict = assertThrows(ApiProblemException.class, () -> store.find(key, "h2"));
            assertEquals(409, conflict.problem().status());
            assertEquals(ProblemCodes.IDEMPOTENCY_CONFLICT, conflict.problem().code());
            assertThrows(ApiProblemException.class, () -> store.save(key, "h2", response));
        });
    }

    // ---- AC 4: keys are scoped per MFI; table has mfi_id NOT NULL, RLS and an RLS test ----

    @Test
    void CH06_keysAreScopedPerMfi() throws Exception {
        String key = key();
        mvc.perform(createLoan(MFI_A, key, "100.00")).andExpect(status().isCreated());
        // The same key from another MFI is a different key: no replay, no conflict.
        mvc.perform(createLoan(MFI_B, key, "200.00")).andExpect(status().isCreated())
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER))
                .andExpect(jsonPath("$.amount").value("200.00"));
        assertEquals(2, controller.runs.get());
    }

    @Test
    void CH06_idempotencyTableHasMfiIdNotNullAndForcedRls() {
        pg.assertTenantScoped(SCHEMA, IdempotencyTables.IDEMPOTENCY_KEY);
        pg.assertNoBypassRls(role);
        pg.assertIsolated(role, SCHEMA + "." + IdempotencyTables.IDEMPOTENCY_KEY,
                "INSERT INTO " + SCHEMA + "." + IdempotencyTables.IDEMPOTENCY_KEY
                        + " (mfi_id, idempotency_key, request_hash, created_at, expires_at)"
                        + " VALUES (?, gen_random_uuid(), 'h', now(), now() + interval '7 days')");
    }

    @Test
    void CH06_withoutTenantTheStoreRefusesToWork() {
        IdempotencyStore store = IdempotencyStore.jdbc(ds, CLOCK);
        assertThrows(com.smss.chassis.tenant.MissingTenantException.class,
                () -> store.find(UUID.randomUUID(), "h"));
    }

    // ---- AC 5: stored keys expire after 7 days [Default], configurable ----

    @Test
    void CH06_storedKeysExpireAfterSevenDaysByDefault() throws Exception {
        assertEquals(Duration.ofDays(7), IdempotencyStore.DEFAULT_RETENTION);
        String key = key();
        mvc.perform(createLoan(MFI_A, key, "100.00")).andExpect(status().isCreated());
        NOW.set(T0.plus(Duration.ofDays(7)).minusSeconds(1));
        mvc.perform(createLoan(MFI_A, key, "100.00"))
                .andExpect(header().string(IdempotencyFilter.REPLAYED_HEADER, "true"));
        NOW.set(T0.plus(Duration.ofDays(7)));
        // Expired: the key is free again, even with a different body.
        mvc.perform(createLoan(MFI_A, key, "300.00")).andExpect(status().isCreated())
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER))
                .andExpect(jsonPath("$.amount").value("300.00"));
        assertEquals(2, controller.runs.get());
    }

    @Test
    void CH06_retentionIsConfigurable() throws Exception {
        mvc = mvc(IdempotencyStore.jdbc(ds, CLOCK, Duration.ofHours(1)));
        String key = key();
        mvc.perform(createLoan(MFI_A, key, "100.00")).andExpect(status().isCreated());
        NOW.set(T0.plus(Duration.ofHours(1)));
        mvc.perform(createLoan(MFI_A, key, "100.00"))
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER));
        assertEquals(2, controller.runs.get());
        assertThrows(IllegalArgumentException.class, () -> IdempotencyStore.jdbc(ds, CLOCK, Duration.ZERO));
    }

    @Test
    void CH06_retentionJobDeletesOnlyExpiredKeysOfEveryMfi() throws Exception {
        String old = key();
        mvc.perform(createLoan(MFI_A, old, "1.00")).andExpect(status().isCreated());
        mvc.perform(createLoan(MFI_B, old, "1.00")).andExpect(status().isCreated());
        NOW.set(T0.plus(Duration.ofDays(6)));
        String fresh = key();
        mvc.perform(createLoan(MFI_A, fresh, "1.00")).andExpect(status().isCreated());
        NOW.set(T0.plus(Duration.ofDays(8)));

        IdempotencyRetentionJob job = new IdempotencyRetentionJob(ds, CLOCK, 1);
        assertThrows(IllegalStateException.class, () -> TenantContext.runAs(MFI_A, job::purge));
        assertTrue(job.purge() >= 2);
        JdbcTemplate admin = new JdbcTemplate(pg.adminDataSource());
        assertEquals(0, admin.queryForObject("SELECT count(*) FROM " + SCHEMA + "." + IdempotencyTables.IDEMPOTENCY_KEY
                + " WHERE idempotency_key = ?::uuid", Integer.class, old));
        assertEquals(1, admin.queryForObject("SELECT count(*) FROM " + SCHEMA + "." + IdempotencyTables.IDEMPOTENCY_KEY
                + " WHERE idempotency_key = ?::uuid", Integer.class, fresh));
    }

    // ---- AC 6: concurrent requests with the same key run the handler once ----

    @Test
    void CH06_concurrentRequestsWithTheSameKeyRunTheHandlerOnce() throws Exception {
        String key = key();
        controller.entered = new CountDownLatch(1);
        controller.release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first = pool.submit(() -> mvc.perform(createLoan(MFI_A, key, "50.00")).andReturn());
            assertTrue(controller.entered.await(10, TimeUnit.SECONDS));
            Future<MvcResult> second = pool.submit(() -> mvc.perform(createLoan(MFI_A, key, "50.00")).andReturn());
            Thread.sleep(300); // the second request is now waiting on the first one's key
            controller.release.countDown();
            MvcResult a = first.get(20, TimeUnit.SECONDS);
            MvcResult b = second.get(20, TimeUnit.SECONDS);
            assertEquals(1, controller.runs.get(), "the handler ran more than once");
            assertEquals(201, a.getResponse().getStatus());
            assertEquals(201, b.getResponse().getStatus());
            assertArrayEquals(a.getResponse().getContentAsByteArray(), b.getResponse().getContentAsByteArray());
            assertNull(a.getResponse().getHeader(IdempotencyFilter.REPLAYED_HEADER));
            assertEquals("true", b.getResponse().getHeader(IdempotencyFilter.REPLAYED_HEADER));
        } finally {
            controller.release.countDown();
            pool.shutdownNow();
        }
    }

    // ---- security fixes: principal binding, body cap, multipart ----

    private static void signIn(String subject) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(subject).claim("azp", "web-workspace")
                .claim("mfi_id", MFI_A.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void CH06_SEC_aKeyReusedByAnotherPrincipalIsAConflictAndNeverReplays() throws Exception {
        String key = key();
        signIn("officer-1");
        mvc.perform(createLoan(MFI_A, key, "100.00")).andExpect(status().isCreated());
        signIn("officer-2");
        mvc.perform(createLoan(MFI_A, key, "100.00"))
                .andExpect(status().isConflict())
                .andExpect(header().doesNotExist(IdempotencyFilter.REPLAYED_HEADER))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ProblemCodes.IDEMPOTENCY_CONFLICT))
                .andExpect(jsonPath("$.loan_no").doesNotExist());
        SecurityContextHolder.clearContext();
        mvc.perform(createLoan(MFI_A, key, "100.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ProblemCodes.IDEMPOTENCY_CONFLICT));
        signIn("officer-1");
        mvc.perform(createLoan(MFI_A, key, "100.00")).andExpect(status().isCreated())
                .andExpect(header().string(IdempotencyFilter.REPLAYED_HEADER, "true"));
        assertEquals(1, controller.runs.get());
    }

    private MockMvc cappedMvc(int maxBody, int maxMultipart) {
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new Advice())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JSON))
                .addFilters(new TestTenantFilter(), new IdempotencyFilter(IdempotencyStore.jdbc(ds, CLOCK),
                        new ProblemMessages(), JSON, IdempotencyFilter::isStateChanging, maxBody, maxMultipart))
                .build();
    }

    @Test
    void CH06_SEC_aBodyOverTheConfiguredCapIsRejectedWith413BeforeTheHandler() throws Exception {
        MockMvc capped = cappedMvc(20, 1000);
        capped.perform(createLoan(MFI_A, key(), "1.00")).andExpect(status().isCreated()); // 17 bytes
        capped.perform(createLoan(MFI_A, key(), "123456789.00"))
                .andExpect(status().is(413))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ProblemCodes.REQUEST_TOO_LARGE))
                .andExpect(jsonPath("$.status").value(413));
        assertEquals(1, controller.runs.get());
    }

    @Test
    void CH06_SEC_theDefaultCapIsOneMebibyte() throws Exception {
        assertEquals(1024 * 1024, IdempotencyFilter.DEFAULT_MAX_BODY_BYTES);
        String big = "{\"amount\":\"1.00\",\"pad\":\"" + "x".repeat(IdempotencyFilter.DEFAULT_MAX_BODY_BYTES) + "\"}";
        mvc.perform(post("/loans").header("X-Mfi", MFI_A.toString()).header(IdempotencyStore.HEADER, key())
                        .contentType(MediaType.APPLICATION_JSON).content(big))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.code").value(ProblemCodes.REQUEST_TOO_LARGE));
        assertEquals(0, controller.runs.get());
    }

    @Test
    void CH06_SEC_aBodyWithoutContentLengthIsReadOnlyUpToTheCap() throws Exception {
        IdempotencyFilter filter = new IdempotencyFilter(IdempotencyStore.jdbc(ds, CLOCK), new ProblemMessages(), JSON,
                IdempotencyFilter::isStateChanging, 8, 1000);
        MockHttpServletRequest raw = new MockHttpServletRequest("POST", "/loans");
        raw.addHeader(IdempotencyStore.HEADER, key());
        raw.setContentType(MediaType.APPLICATION_JSON_VALUE);
        byte[] endless = new byte[1 << 20];
        AtomicInteger read = new AtomicInteger();
        HttpServletRequest chunked = new HttpServletRequestWrapper(raw) {
            @Override
            public int getContentLength() {
                return -1;
            }

            @Override
            public long getContentLengthLong() {
                return -1;
            }

            @Override
            public ServletInputStream getInputStream() {
                ByteArrayInputStream in = new ByteArrayInputStream(endless);
                return new ServletInputStream() {
                    @Override
                    public int read() {
                        int b = in.read();
                        if (b >= 0) {
                            read.incrementAndGet();
                        }
                        return b;
                    }

                    @Override
                    public boolean isFinished() {
                        return in.available() == 0;
                    }

                    @Override
                    public boolean isReady() {
                        return true;
                    }

                    @Override
                    public void setReadListener(ReadListener listener) {
                    }
                };
            }
        };
        MockHttpServletResponse response = new MockHttpServletResponse();
        TenantContext.runAs(MFI_A, () -> {
            try {
                filter.doFilter(chunked, response, (rq, rs) -> {
                    throw new AssertionError("handler ran");
                });
            } catch (IOException | ServletException e) {
                throw new IllegalStateException(e);
            }
        });
        assertEquals(413, response.getStatus());
        assertTrue(response.getContentAsString().contains(ProblemCodes.REQUEST_TOO_LARGE));
        assertTrue(read.get() <= 9, "read " + read.get() + " bytes past a cap of 8");
    }

    @Test
    void CH06_SEC_multipartIsBoundedByItsOwnCapAndLeftUnreadForTheHandler() throws Exception {
        MockMvc capped = cappedMvc(8, 200);
        String key = key();
        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", "PDF-1".getBytes());
        capped.perform(multipart("/documents").file(file).header("X-Mfi", MFI_A.toString())
                        .header(IdempotencyStore.HEADER, key))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.size").value(5));
        capped.perform(multipart("/documents").file(file).header("X-Mfi", MFI_A.toString())
                        .header(IdempotencyStore.HEADER, key))
                .andExpect(status().isCreated())
                .andExpect(header().string(IdempotencyFilter.REPLAYED_HEADER, "true"));
        assertEquals(1, controller.runs.get());

        MockMultipartFile big = new MockMultipartFile("file", "b.pdf", "application/pdf", new byte[500]);
        capped.perform(multipart("/documents").file(big).header("X-Mfi", MFI_A.toString())
                        .header(IdempotencyStore.HEADER, key())
                        .with(r -> {
                            r.setContent(new byte[600]); // the declared Content-Length
                            return r;
                        }))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.code").value(ProblemCodes.REQUEST_TOO_LARGE));
        assertEquals(1, controller.runs.get());
    }
}
