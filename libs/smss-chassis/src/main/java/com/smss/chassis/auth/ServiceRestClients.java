package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.correlation.CorrelationId;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

/**
 * The pre-configured outbound REST client for service-to-service calls (D-14). Start from the
 * {@code RestClient.Builder} bean Spring Boot provides (it already carries the observation /
 * trace-context propagation) and add the chassis interceptor:
 * <pre>{@code
 * @Bean
 * RestClient financeClient(RestClient.Builder builder, ServiceTokenProvider tokens) {
 *     return ServiceRestClients.configure(builder.clone(), tokens).baseUrl("http://finance:8080").build();
 * }
 * }</pre>
 * Every request then carries {@code Authorization: Bearer <client-credentials token>} and the current
 * {@link CorrelationId} in {@value CorrelationId#HEADER}. Headers a caller sets explicitly are kept.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public final class ServiceRestClients {

    private ServiceRestClients() {
    }

    /** Adds {@link #interceptor(ServiceTokenProvider)} to {@code builder} and returns it. */
    public static RestClient.Builder configure(RestClient.Builder builder, ServiceTokenProvider tokens) {
        return Objects.requireNonNull(builder, "builder").requestInterceptor(interceptor(tokens));
    }

    /** Interceptor adding the bearer token and the correlation ID; for clients built another way. */
    public static ClientHttpRequestInterceptor interceptor(ServiceTokenProvider tokens) {
        Objects.requireNonNull(tokens, "tokens");
        return (request, body, execution) -> {
            HttpHeaders headers = request.getHeaders();
            if (!headers.containsHeader(HttpHeaders.AUTHORIZATION)) {
                headers.setBearerAuth(tokens.accessToken());
            }
            if (!headers.containsHeader(CorrelationId.HEADER)) {
                CorrelationId.current().ifPresent(id -> headers.set(CorrelationId.HEADER, id));
            }
            return execution.execute(request, body);
        };
    }
}
