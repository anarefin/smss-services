package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * OAuth 2.0 client-credentials grant against Keycloak (D-14). The token is fetched on first use,
 * reused while valid and fetched again once fewer than {@code refreshSkew} remain before its
 * {@code expires_in}, so an outbound call never carries a token about to expire. Thread-safe: one
 * fetch at a time, readers see the cached token without locking. Errors name the client and HTTP
 * status but never the secret or the token endpoint's response body.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public final class ClientCredentialsTokenProvider implements ServiceTokenProvider {

    /** [Default] refresh this long before expiry; configurable per provider. */
    public static final Duration DEFAULT_REFRESH_SKEW = Duration.ofSeconds(30);

    private record Cached(String token, Instant refreshAt) {
    }

    private final URI tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final Duration refreshSkew;
    private final SmssClock clock;
    private final RestClient http;
    private volatile Cached cached;

    /** {@link #DEFAULT_REFRESH_SKEW}, system clock, plain {@link RestClient}. */
    public ClientCredentialsTokenProvider(URI tokenUri, String clientId, String clientSecret) {
        this(tokenUri, clientId, clientSecret, DEFAULT_REFRESH_SKEW, SmssClock.system(), RestClient.create());
    }

    /**
     * @param refreshSkew how long before expiry a new token is fetched (not negative)
     * @param clock       time source for expiry
     * @param http        client for the token endpoint (not one configured by {@link ServiceRestClients})
     */
    public ClientCredentialsTokenProvider(URI tokenUri, String clientId, String clientSecret, Duration refreshSkew,
                                          SmssClock clock, RestClient http) {
        this.tokenUri = Objects.requireNonNull(tokenUri, "tokenUri");
        this.clientId = Objects.requireNonNull(clientId, "clientId");
        this.clientSecret = Objects.requireNonNull(clientSecret, "clientSecret");
        this.refreshSkew = Objects.requireNonNull(refreshSkew, "refreshSkew");
        if (refreshSkew.isNegative()) {
            throw new IllegalArgumentException("refreshSkew must not be negative");
        }
        this.clock = Objects.requireNonNull(clock, "clock");
        this.http = Objects.requireNonNull(http, "http");
    }

    @Override
    public String accessToken() {
        Cached current = cached;
        if (current != null && clock.now().isBefore(current.refreshAt())) {
            return current.token();
        }
        return refresh();
    }

    /** Drops the cached token, so the next {@link #accessToken()} fetches a new one. */
    public void invalidate() {
        cached = null;
    }

    /** The Keycloak client id this provider authenticates as. */
    public String clientId() {
        return clientId;
    }

    private synchronized String refresh() {
        Cached current = cached;
        Instant now = clock.now();
        if (current != null && now.isBefore(current.refreshAt())) {
            return current.token();
        }
        Map<?, ?> body = requestToken();
        Object token = body == null ? null : body.get("access_token");
        if (!(token instanceof String t) || t.isBlank()) {
            throw new IllegalStateException("Token endpoint returned no access_token for client " + clientId);
        }
        long expiresIn = body.get("expires_in") instanceof Number n ? n.longValue() : 0L;
        Duration lifetime = Duration.ofSeconds(Math.max(expiresIn, 0L));
        Duration early = refreshSkew.compareTo(lifetime) < 0 ? refreshSkew : lifetime.dividedBy(2);
        cached = new Cached(t, now.plus(lifetime).minus(early));
        return t;
    }

    private Map<?, ?> requestToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        try {
            return http.post().uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("Token request for client " + clientId + " failed with HTTP "
                    + e.getStatusCode().value(), null);
        } catch (RestClientException e) {
            throw new IllegalStateException("Token request for client " + clientId + " failed: "
                    + e.getClass().getSimpleName(), null);
        }
    }

    @Override
    public String toString() {
        return "ClientCredentialsTokenProvider[" + clientId + " @ " + tokenUri + "]";
    }
}
