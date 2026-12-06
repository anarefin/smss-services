package com.smss.chassis.inbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.auth.CallerIdentity;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.JsonNode;

/**
 * The body of a consumer's {@code POST /events} controller (D-30, §18.3): accepts only the relay's
 * service token, reads and validates the §18.3 envelope, and runs the handler once per event_id
 * through {@link InboxGuard}, with the tenant set from the envelope's mfi_id.
 *
 * <pre>{@code
 * @PostMapping("/events")
 * ResponseEntity<Void> events(@RequestBody JsonNode body) {
 *     return endpoint.receive(currentCaller(), body, eventService::handle);
 * }
 * }</pre>
 *
 * <p>Answers: 204 when the event was processed now or before (redelivery), or held ahead of a gap; 401 {@code UNAUTHENTICATED}
 * without a caller; 403 {@code FORBIDDEN} for any caller but the relay's service account; 400
 * {@code VALIDATION_FAILED} for a malformed envelope; whatever the handler throws otherwise (rendered by
 * {@link com.smss.chassis.problem.ProblemAdvice}, 500 for an unexpected exception), after the inbox row
 * was rolled back, so the relay retries. Unknown envelope and payload fields are ignored (additive
 * contract changes); the handler gets the payload as a {@link JsonNode}.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#05")
public final class EventsEndpoint {

    /** Keycloak client id of cdc-relay, the only caller of {@code POST /events} (D-14, D-30). */
    public static final String RELAY_CLIENT_ID = "cdc-relay";

    private final Dispatch dispatch;
    private final String consumer;
    private final String relayClientId;

    /** How an event reaches the handler: {@link InboxGuard} or {@link OrderedInbox}. */
    @FunctionalInterface
    private interface Dispatch {
        void deliver(String consumer, EventEnvelope envelope, Consumer<EventEnvelope> handler);
    }

    /** The endpoint of {@code consumer} (the service's package name) accepting {@value #RELAY_CLIENT_ID}. */
    public EventsEndpoint(InboxGuard guard, String consumer) {
        this(guard, consumer, RELAY_CLIENT_ID);
    }

    public EventsEndpoint(InboxGuard guard, String consumer, String relayClientId) {
        this((Dispatch) Objects.requireNonNull(guard, "guard")::handleOnce, consumer, relayClientId);
    }

    /**
     * The endpoint of {@code consumer} that processes each aggregate's events in aggregate_seq order
     * through {@code inbox} (§18.3, OI-17): an event ahead of a gap is held and still answered 204. Since 0.3.0.
     */
    public EventsEndpoint(OrderedInbox inbox, String consumer) {
        this(inbox, consumer, RELAY_CLIENT_ID);
    }

    /** As {@link #EventsEndpoint(OrderedInbox, String)} for another relay client id. Since 0.3.0. */
    public EventsEndpoint(OrderedInbox inbox, String consumer, String relayClientId) {
        this((Dispatch) Objects.requireNonNull(inbox, "inbox")::handleInOrder, consumer, relayClientId);
    }

    private EventsEndpoint(Dispatch dispatch, String consumer, String relayClientId) {
        this.dispatch = dispatch;
        this.consumer = Objects.requireNonNull(consumer, "consumer");
        this.relayClientId = Objects.requireNonNull(relayClientId, "relayClientId");
    }

    /**
     * Handles one delivery: relay check, envelope validation, then {@link InboxGuard#handleOnce} (or
     * {@link OrderedInbox#handleInOrder}). The
     * 204 is returned only after the inbox row (and the handler's work) committed.
     *
     * @param caller the verified caller from the service's JWT (smss-chassis#08), or {@code null}
     */
    public ResponseEntity<Void> receive(CallerIdentity caller, JsonNode body, Consumer<EventEnvelope> handler) {
        Objects.requireNonNull(handler, "handler");
        requireRelay(caller);
        dispatch.deliver(consumer, readEnvelope(body), handler);
        return ResponseEntity.noContent().build();
    }

    /** 401 without a caller; 403 unless it is the relay client's service account (no tenant). */
    private void requireRelay(CallerIdentity caller) {
        if (caller == null) {
            throw new ApiProblemException(401, ProblemCodes.UNAUTHENTICATED);
        }
        if (!relayClientId.equals(caller.clientId()) || caller.mfiId() != null) {
            throw new ApiProblemException(403, ProblemCodes.FORBIDDEN);
        }
    }

    /**
     * The §18.3 envelope from its wire form ({@code libs/smss-chassis/contracts/events/EventEnvelope.json}).
     * Every envelope field must be present ({@code value_date} and {@code correlation_id} may be
     * {@code null}); fields not in the envelope are ignored; the payload stays a {@link JsonNode}.
     *
     * @throws ApiProblemException 400 {@code VALIDATION_FAILED} for a malformed envelope
     */
    public static EventEnvelope readEnvelope(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw invalid();
        }
        try {
            JsonNode payload = required(body, "payload");
            if (!payload.isObject()) {
                throw invalid();
            }
            return new EventEnvelope(
                    UUID.fromString(text(body, "event_id")),
                    text(body, "event_type"),
                    integral(body, "event_version", Integer.MAX_VALUE).intValue(),
                    UUID.fromString(text(body, "mfi_id")),
                    text(body, "source"),
                    text(body, "aggregate_id"),
                    integral(body, "aggregate_seq", Long.MAX_VALUE),
                    Instant.parse(text(body, "occurred_at")),
                    nullable(body, "value_date") == null ? null : LocalDate.parse(nullable(body, "value_date")),
                    nullable(body, "correlation_id"),
                    payload);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            throw invalid();
        }
    }

    private static JsonNode required(JsonNode body, String field) {
        JsonNode node = body.get(field);
        if (node == null) {
            throw invalid();
        }
        return node;
    }

    private static String text(JsonNode body, String field) {
        JsonNode node = required(body, field);
        if (!node.isString()) {
            throw invalid();
        }
        return node.stringValue();
    }

    private static String nullable(JsonNode body, String field) {
        JsonNode node = required(body, field);
        if (node.isNull()) {
            return null;
        }
        if (!node.isString()) {
            throw invalid();
        }
        return node.stringValue();
    }

    private static Long integral(JsonNode body, String field, long max) {
        JsonNode node = required(body, field);
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() < 0 || node.longValue() > max) {
            throw invalid();
        }
        return node.longValue();
    }

    private static ApiProblemException invalid() {
        return new ApiProblemException(400, ProblemCodes.VALIDATION_FAILED);
    }
}
