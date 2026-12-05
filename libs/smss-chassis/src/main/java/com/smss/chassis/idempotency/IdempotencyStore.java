package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.internal.JdbcIdempotencyStore;
import com.smss.chassis.internal.Unimplemented;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;

/**
 * Idempotency-Key store behind {@link IdempotencyFilter} for state-changing POST/PATCH (§18.1): key +
 * request hash + response, kept per MFI ({@link com.smss.chassis.tenant.TenantContext}) for the
 * configured retention. A replay returns the stored response; the same key with a different request
 * hash fails with problem code IDEMPOTENCY_CONFLICT (409). Every method needs a tenant
 * ({@link com.smss.chassis.tenant.MissingTenantException} otherwise).
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#06")
public interface IdempotencyStore {

    /** Request header carrying the key (a UUID). */
    String HEADER = "Idempotency-Key";

    /** §18.1 retention [Default]; configurable with {@link #jdbc(DataSource, SmssClock, Duration)}. */
    Duration DEFAULT_RETENTION = Duration.ofDays(7);

    /**
     * The stored response for {@code key}, or empty for a first request (or an expired key).
     *
     * @throws com.smss.chassis.problem.ApiProblemException IDEMPOTENCY_CONFLICT when {@code key} was
     *         used with a different {@code requestHash}
     */
    Optional<StoredResponse> find(UUID key, String requestHash);

    /**
     * Stores the response of a first request for later replays; a repeat with the same hash is a
     * no-op.
     *
     * @throws com.smss.chassis.problem.ApiProblemException IDEMPOTENCY_CONFLICT when {@code key} is
     *         held for a different {@code requestHash}
     */
    void save(UUID key, String requestHash, StoredResponse response);

    /**
     * Runs {@code handler} at most once per (tenant, key) within the retention and returns the response
     * to send: the handler's own on the first request, the stored one on a replay. A concurrent request
     * with the same key waits for the first to finish, then gets its stored response. A handler
     * response with status 5xx, or a handler exception, is not stored, so a retry runs the handler
     * again. The key is held on its own database connection while the handler runs.
     *
     * @throws com.smss.chassis.problem.ApiProblemException IDEMPOTENCY_CONFLICT when {@code key} is
     *         held for a different {@code requestHash}
     */
    StoredResponse runOnce(UUID key, String requestHash, Supplier<StoredResponse> handler);

    /**
     * The store on {@link IdempotencyTables#IDEMPOTENCY_KEY} through {@code dataSource}, the service's
     * tenant-scoped {@code DataSource}, with the [Default] retention of {@link #DEFAULT_RETENTION}.
     *
     * @param clock where creation and expiry times come from (SIM-007)
     */
    static IdempotencyStore jdbc(DataSource dataSource, SmssClock clock) {
        return jdbc(dataSource, clock, DEFAULT_RETENTION);
    }

    /** As {@link #jdbc(DataSource, SmssClock)} with a configured, positive {@code retention}. */
    static IdempotencyStore jdbc(DataSource dataSource, SmssClock clock, Duration retention) {
        return new JdbcIdempotencyStore(dataSource, clock, retention);
    }

    /** Placeholder used before smss-chassis#06 shipped: every call throws NotYetImplementedException. */
    static IdempotencyStore unimplemented() {
        return Unimplemented.of(IdempotencyStore.class, "idempotency", "smss-chassis#06");
    }
}
