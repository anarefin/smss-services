package com.smss.chassis.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.correlation.CorrelationId;
import com.smss.chassis.problem.Problem;
import com.smss.chassis.tenant.TenantContext;
import jakarta.servlet.Filter;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcClientHttpRequestFactory;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * smss-chassis#08 (D-14): service-to-service client-credentials JWT against a real Keycloak
 * (Testcontainer, the Compose realm {@code deploy/keycloak/import/smss-realm.json}) plus a second
 * realm. Outbound: {@link ServiceRestClients} with {@link ClientCredentialsTokenProvider}. Inbound:
 * {@link ServiceSecurity} on a Spring MVC + Spring Security context, called through MockMvc.
 */
class ServiceToServiceJwtTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String IMAGE = "quay.io/keycloak/keycloak:26.8";
    private static final UUID MFI = UUID.fromString("0192ab00-0000-7000-8000-000000000001");
    private static final String TENANT_CLIENT = "ch08-tenant-caller";
    private static final String NO_AUDIENCE_CLIENT = "ch08-no-audience";
    private static final String SERVICE_CLIENT = "loan-servicing";

    @TempDir
    static Path realms;

    private static GenericContainer<?> keycloak;
    private static AnnotationConfigWebApplicationContext context;
    private static MockMvc mockMvc;
    private static final ListAppender<ILoggingEvent> LOGS = new ListAppender<>();

    @BeforeAll
    static void startKeycloakAndService() throws IOException {
        writeRealms();
        keycloak = new GenericContainer<>(IMAGE)
                .withCommand("start-dev", "--import-realm")
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin")
                .withEnv("JAVA_OPTS_KC_HEAP", "-XX:MaxRAMPercentage=60")
                .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withMemory(768L * 1024 * 1024))
                // per file and world-readable: Keycloak runs as uid 1000, the JUnit temp dir is 0700
                .withCopyFileToContainer(MountableFile.forHostPath(realms.resolve("smss-realm.json"), 0644),
                        "/opt/keycloak/data/import/smss-realm.json")
                .withCopyFileToContainer(MountableFile.forHostPath(realms.resolve("other-realm.json"), 0644),
                        "/opt/keycloak/data/import/other-realm.json")
                .withLogConsumer(frame -> {
                    String line = frame.getUtf8StringWithoutLineEnding();
                    if (line.contains("ERROR")) {
                        System.err.println("keycloak: " + line);
                    }
                })
                .withExposedPorts(8080)
                .waitingFor(Wait.forHttp("/realms/smss/.well-known/openid-configuration").forPort(8080)
                        .withStartupTimeout(Duration.ofMinutes(4)));
        keycloak.start();

        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(SampleService.class);
        context.refresh();
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                .build();

        LoggerContext logging = (LoggerContext) LoggerFactory.getILoggerFactory();
        LOGS.setContext(logging);
        LOGS.start();
        ((Logger) LoggerFactory.getLogger(SampleController.class)).addAppender(LOGS);
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
        if (keycloak != null) {
            keycloak.stop();
        }
    }

    // --- AC 1: outbound calls carry a valid client-credentials JWT, refreshed before expiry ---------

    @Test
    void CH08_outboundCallCarriesAValidClientCredentialsJwt() {
        ServiceTokenProvider tokens = ServiceTokenProvider.clientCredentials(tokenUri("smss"), SERVICE_CLIENT,
                secret(SERVICE_CLIENT));

        Map<?, ?> whoami = serviceClient(tokens).get().uri("/api/sample/v1/whoami").retrieve().body(Map.class);

        assertEquals(SERVICE_CLIENT, whoami.get("client"));
        assertTrue(((List<?>) whoami.get("roles")).contains("smss-service"), whoami.toString());
        assertNull(whoami.get("mfi_id"), "a platform service account carries no tenant");
    }

    @Test
    void CH08_tokenIsReusedThenRefreshedBeforeItExpires() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.now());
        SmssClock clock = movableClock(now);
        Duration skew = Duration.ofSeconds(30);
        ClientCredentialsTokenProvider tokens = new ClientCredentialsTokenProvider(tokenUri("smss"), SERVICE_CLIENT,
                secret(SERVICE_CLIENT), skew, clock, RestClient.create());

        String first = tokens.accessToken();
        assertEquals(first, tokens.accessToken(), "a valid token is reused");

        // realm access token lifespan is 300 s: refresh happens 30 s before expiry, not at it
        now.set(now.get().plusSeconds(300 - 30 - 1));
        assertEquals(first, tokens.accessToken(), "still outside the refresh window");
        now.set(now.get().plusSeconds(2));
        String refreshed = tokens.accessToken();
        assertNotEquals(first, refreshed, "refreshed inside the skew window, before expiry");

        Map<?, ?> whoami = serviceClient(() -> refreshed).get().uri("/api/sample/v1/whoami").retrieve().body(Map.class);
        assertEquals(SERVICE_CLIENT, whoami.get("client"));
    }

    @Test
    void CH08_tokenRequestWithWrongSecretFailsWithoutLeakingTheSecret() {
        ServiceTokenProvider tokens = ServiceTokenProvider.clientCredentials(tokenUri("smss"), SERVICE_CLIENT,
                "wrong-secret-value");
        IllegalStateException e = assertThrows(IllegalStateException.class, tokens::accessToken);
        assertFalse(e.getMessage().contains("wrong-secret-value"), e.getMessage());
        assertTrue(e.getMessage().contains(SERVICE_CLIENT), e.getMessage());
    }

    // --- AC 2: no token, invalid token, token from another realm -> problem+json --------------------

    @Test
    void CH08_requestWithoutTokenIsRejectedWithProblemJson() {
        RestClientResponseException e = assertThrows(RestClientResponseException.class,
                () -> plainClient().get().uri("/api/sample/v1/whoami").retrieve().toBodilessEntity());
        assertProblem(e, 401, "UNAUTHENTICATED");
        assertTrue(String.valueOf(e.getResponseHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer"));
    }

    @Test
    void CH08_tokenFromAnotherRealmIsRejectedWithProblemJson() {
        String foreign = ServiceTokenProvider.clientCredentials(tokenUri("other"), "intruder", "intruder-secret")
                .accessToken();
        RestClientResponseException e = assertThrows(RestClientResponseException.class,
                () -> serviceClient(() -> foreign).get().uri("/api/sample/v1/whoami").retrieve().toBodilessEntity());
        assertProblem(e, 401, "UNAUTHENTICATED");
    }

    @Test
    void CH08_tokenWithoutTheSmssAudienceIsRejected() {
        String noAudience = ServiceTokenProvider.clientCredentials(tokenUri("smss"), NO_AUDIENCE_CLIENT,
                secret(NO_AUDIENCE_CLIENT)).accessToken();
        RestClientResponseException e = assertThrows(RestClientResponseException.class,
                () -> serviceClient(() -> noAudience).get().uri("/api/sample/v1/whoami").retrieve().toBodilessEntity());
        assertProblem(e, 401, "UNAUTHENTICATED");
    }

    @Test
    void CH08_malformedTokenIsRejectedInKiswahiliWhenAsked() {
        RestClientResponseException e = assertThrows(RestClientResponseException.class,
                () -> serviceClient(() -> "not.a.jwt").get().uri("/api/sample/v1/whoami")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "sw").retrieve().toBodilessEntity());
        Map<?, ?> body = assertProblem(e, 401, "UNAUTHENTICATED");
        assertEquals("Unahitaji kuingia", body.get("title"));
    }

    @Test
    void CH08_authenticatedCallerWithoutTheRoleGetsForbiddenProblemJson() {
        ServiceTokenProvider tokens = ServiceTokenProvider.clientCredentials(tokenUri("smss"), SERVICE_CLIENT,
                secret(SERVICE_CLIENT));
        RestClientResponseException e = assertThrows(RestClientResponseException.class,
                () -> serviceClient(tokens).get().uri("/api/sample/v1/admin").retrieve().toBodilessEntity());
        assertProblem(e, 403, "FORBIDDEN");
    }

    // --- AC 3: caller roles and tenant from the token reach the service layer -----------------------

    @Test
    void CH08_callerRolesAndTenantFromTheTokenAreAvailableToTheServiceLayer() {
        ServiceTokenProvider tokens = ServiceTokenProvider.clientCredentials(tokenUri("smss"), TENANT_CLIENT,
                secret(TENANT_CLIENT));

        Map<?, ?> whoami = serviceClient(tokens).get().uri("/api/sample/v1/whoami").retrieve().body(Map.class);

        assertEquals(TENANT_CLIENT, whoami.get("client"));
        assertEquals(MFI.toString(), whoami.get("mfi_id"));
        assertEquals(MFI.toString(), whoami.get("tenant_context"), "TenantContext is set from the token");
        assertTrue(((List<?>) whoami.get("roles")).contains("accountant"), whoami.toString());
        assertEquals(Boolean.TRUE, whoami.get("is_accountant"));
        assertFalse(String.valueOf(whoami.get("subject")).isBlank());
    }

    @Test
    void CH08_noCallerOutsideARequest() {
        assertTrue(CallerIdentities.current().isEmpty());
        assertThrows(RuntimeException.class, CallerIdentities::require);
    }

    // --- AC 4: correlation ID on outbound calls, in logs with the trace ID ---------------------------

    @Test
    void CH08_correlationIdIsPropagatedOutboundAndLoggedWithTheTraceId() {
        ServiceTokenProvider tokens = ServiceTokenProvider.clientCredentials(tokenUri("smss"), SERVICE_CLIENT,
                secret(SERVICE_CLIENT));
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        LOGS.list.clear();

        Map<?, ?> whoami = CorrelationId.callWith("ptx-0193f1c2", () -> serviceClient(tokens).get()
                .uri("/api/sample/v1/whoami")
                .header("traceparent", "00-" + traceId + "-00f067aa0ba902b7-01")
                .retrieve().body(Map.class));

        assertEquals("ptx-0193f1c2", whoami.get("correlation_id"), "callee saw the caller's correlation id");
        PatternLayout layout = new PatternLayout();
        layout.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        layout.setPattern(CorrelationId.LOG_PATTERN + "%msg");
        layout.start();
        List<String> lines = LOGS.list.stream().map(layout::doLayout).toList();
        assertTrue(lines.stream().anyMatch(l -> l.contains(traceId) && l.contains("ptx-0193f1c2")
                && l.contains("whoami served")), lines.toString());
        assertTrue(CorrelationId.current().isEmpty(), "correlation id does not leak out of callWith");
    }

    @Test
    void CH08_inboundCallWithoutCorrelationIdGetsOneAndEchoesIt() {
        ServiceTokenProvider tokens = ServiceTokenProvider.clientCredentials(tokenUri("smss"), SERVICE_CLIENT,
                secret(SERVICE_CLIENT));
        var response = serviceClient(tokens).get().uri("/api/sample/v1/whoami").retrieve().toEntity(Map.class);
        String echoed = response.getHeaders().getFirst(CorrelationId.HEADER);
        assertFalse(echoed == null || echoed.isBlank());
        assertEquals(echoed, response.getBody().get("correlation_id"));
    }

    @Test
    void CH08_unsafeInboundCorrelationIdIsReplaced() {
        ServiceTokenProvider tokens = ServiceTokenProvider.clientCredentials(tokenUri("smss"), SERVICE_CLIENT,
                secret(SERVICE_CLIENT));
        var response = serviceClient(tokens).get().uri("/api/sample/v1/whoami")
                .header(CorrelationId.HEADER, "bad value with spaces").retrieve().toEntity(Map.class);
        String id = String.valueOf(response.getBody().get("correlation_id"));
        assertFalse(id.contains(" "), id);
    }

    // --- sample service -----------------------------------------------------------------------------

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    static class SampleService {

        @Bean
        JwtDecoder jwtDecoder() {
            return ServiceSecurity.jwtDecoder(issuer("smss"), keycloakUrl() + "/realms/smss/protocol/openid-connect/certs",
                    ServiceSecurity.DEFAULT_AUDIENCE);
        }

        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder) throws Exception {
            return ServiceSecurity.apply(http, decoder).build();
        }

        @Bean
        SampleController sampleController() {
            return new SampleController();
        }
    }

    @RestController
    static class SampleController {

        private static final org.slf4j.Logger LOG = LoggerFactory.getLogger(SampleController.class);

        @GetMapping("/api/sample/v1/whoami")
        Map<String, Object> whoami() {
            CallerIdentity caller = CallerIdentities.require();
            LOG.info("whoami served");
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("subject", caller.subject());
            m.put("client", caller.clientId());
            m.put("roles", List.copyOf(caller.roles()));
            m.put("is_accountant", caller.hasRole("accountant"));
            m.put("mfi_id", caller.mfiId() == null ? null : caller.mfiId().toString());
            m.put("tenant_context", TenantContext.current().map(UUID::toString).orElse(null));
            m.put("correlation_id", CorrelationId.current().orElse(null));
            return m;
        }

        @GetMapping("/api/sample/v1/admin")
        String admin() {
            if (!CallerIdentities.require().hasRole("mfi-admin")) {
                throw new AccessDeniedException("mfi-admin required");
            }
            return "ok";
        }
    }

    // --- helpers ------------------------------------------------------------------------------------

    private static RestClient serviceClient(ServiceTokenProvider tokens) {
        return ServiceRestClients.configure(RestClient.builder(), tokens)
                .requestFactory(new MockMvcClientHttpRequestFactory(mockMvc))
                .build();
    }

    private static RestClient plainClient() {
        return RestClient.builder().requestFactory(new MockMvcClientHttpRequestFactory(mockMvc)).build();
    }

    private static Map<?, ?> assertProblem(RestClientResponseException e, int status, String code) {
        assertEquals(HttpStatusCode.valueOf(status), e.getStatusCode());
        MediaType type = e.getResponseHeaders().getContentType();
        assertTrue(type != null && type.isCompatibleWith(MediaType.parseMediaType(Problem.MEDIA_TYPE)), "content type " + type);
        Map<?, ?> body = JSON.readValue(e.getResponseBodyAsString(StandardCharsets.UTF_8), Map.class);
        assertEquals(code, body.get("code"));
        assertEquals(status, ((Number) body.get("status")).intValue());
        String text = e.getResponseBodyAsString(StandardCharsets.UTF_8);
        assertFalse(text.contains("Jwt") || text.contains("Exception") || text.contains("signature"), text);
        return body;
    }

    private static SmssClock movableClock(AtomicReference<Instant> now) {
        return new SmssClock() {
            @Override
            public Instant now() {
                return now.get();
            }

            @Override
            public ZoneId zone() {
                return SmssClock.EAT;
            }
        };
    }

    private static String keycloakUrl() {
        return "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(8080);
    }

    private static String issuer(String realm) {
        return keycloakUrl() + "/realms/" + realm;
    }

    private static URI tokenUri(String realm) {
        return URI.create(issuer(realm) + "/protocol/openid-connect/token");
    }

    private static String secret(String clientId) {
        return "ch08-secret-" + clientId;
    }

    /** The Compose realm with test secrets and two test clients, plus a foreign realm. */
    private static void writeRealms() throws IOException {
        String raw = Files.readString(Path.of(System.getProperty("smss.chassis.keycloakRealm")));
        ObjectNode realm = (ObjectNode) JSON.readTree(raw);
        for (JsonNode c : realm.withArray("clients")) {
            if (c.has("secret")) {
                ((ObjectNode) c).put("secret", secret(c.get("clientId").asString()));
            }
        }
        ArrayNode clients = realm.withArray("clients");
        clients.add(client(TENANT_CLIENT, secret(TENANT_CLIENT), List.of("smss-tenant")));
        clients.add(client(NO_AUDIENCE_CLIENT, secret(NO_AUDIENCE_CLIENT), List.of()));
        ArrayNode users = realm.withArray("users");
        ObjectNode tenantUser = users.addObject();
        tenantUser.put("username", "service-account-" + TENANT_CLIENT);
        tenantUser.put("enabled", true);
        tenantUser.put("serviceAccountClientId", TENANT_CLIENT);
        tenantUser.putArray("realmRoles").add("accountant");
        tenantUser.putObject("attributes").putArray("mfi_id").add(MFI.toString());
        Files.writeString(realms.resolve("smss-realm.json"), JSON.writeValueAsString(realm));

        ObjectNode other = JSON.createObjectNode();
        other.put("realm", "other");
        other.put("enabled", true);
        ObjectNode intruder = client("intruder", "intruder-secret", List.of());
        ObjectNode audience = intruder.putArray("protocolMappers").addObject();
        audience.put("name", "smss-audience");
        audience.put("protocol", "openid-connect");
        audience.put("protocolMapper", "oidc-audience-mapper");
        audience.putObject("config").put("included.custom.audience", "smss").put("access.token.claim", "true");
        other.putArray("clients").add(intruder);
        Files.writeString(realms.resolve("other-realm.json"), JSON.writeValueAsString(other));
    }

    private static ObjectNode client(String clientId, String secret, List<String> scopes) {
        ObjectNode c = JSON.createObjectNode();
        c.put("clientId", clientId);
        c.put("enabled", true);
        c.put("protocol", "openid-connect");
        c.put("publicClient", false);
        c.put("clientAuthenticatorType", "client-secret");
        c.put("secret", secret);
        c.put("serviceAccountsEnabled", true);
        c.put("standardFlowEnabled", false);
        c.put("directAccessGrantsEnabled", false);
        ArrayNode s = c.putArray("defaultClientScopes");
        scopes.forEach(s::add);
        return c;
    }
}
