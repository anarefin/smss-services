package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Idempotency-Key store behind the filter for state-changing POST/PATCH (§18.1): key + request hash
 * + response, kept for the configured retention. A replay returns the stored response; the same key
 * with a different request hash fails with problem code IDEMPOTENCY_CONFLICT (409).
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#06")
public interface IdempotencyStore {

    /** Request header carrying the key (a UUID). */
    String HEADER = "Idempotency-Key";

    /** §18.1 retention; the store reads its actual value from configuration. */
    Duration DEFAULT_RETENTION = Duration.ofDays(7);

    /**
     * The stored response for {@code key}, or empty for a first request.
     *
     * @throws com.smss.chassis.problem.ApiProblemException IDEMPOTENCY_CONFLICT when {@code key} was
     *         used with a different {@code requestHash}
     */
    Optional<StoredResponse> find(UUID key, String requestHash);

    /** Stores the response of a first request for later replays. */
    void save(UUID key, String requestHash, StoredResponse response);

    /** Placeholder until smss-chassis#06 ships: every call throws NotYetImplementedException. */
    static IdempotencyStore unimplemented() {
        return Unimplemented.of(IdempotencyStore.class, "idempotency", "smss-chassis#06");
    }
}
