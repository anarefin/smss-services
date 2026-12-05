package com.smss.chassis.internal;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.idempotency.IdempotencyTables;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.workflow.ActivityIdempotency;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Not public API. {@link ActivityIdempotency} on the idempotency_key table: claims the key with an
 * INSERT in the caller's transaction (a concurrent claim waits on the primary key), replacing an
 * expired row; the claim commits or rolls back with the work.
 */
public final class JdbcActivityIdempotency implements ActivityIdempotency {

    private static final String T = IdempotencyTables.IDEMPOTENCY_KEY;
    private static final String CLAIM = "INSERT INTO " + T + " AS k (mfi_id, idempotency_key, request_hash, status,"
            + " created_at, expires_at) VALUES (?, ?, ?, 204, ?, ?)"
            + " ON CONFLICT (mfi_id, idempotency_key) DO UPDATE SET request_hash = EXCLUDED.request_hash,"
            + " status = EXCLUDED.status, content_type = NULL, body = NULL, created_at = EXCLUDED.created_at,"
            + " expires_at = EXCLUDED.expires_at WHERE k.expires_at <= EXCLUDED.created_at";
    private static final String HASH = "SELECT request_hash FROM " + T + " WHERE mfi_id = ? AND idempotency_key = ?";

    private final DataSource dataSource;
    private final SmssClock clock;
    private final Duration retention;
    private final JdbcTemplate jdbc;

    public JdbcActivityIdempotency(DataSource dataSource, SmssClock clock, Duration retention) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.retention = Objects.requireNonNull(retention, "retention");
        if (retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("retention must be positive: " + retention);
        }
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public boolean runOnce(UUID key, Runnable work) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(work, "work");
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.hasResource(dataSource)) {
            throw new IllegalStateException("The activity's Idempotency-Key must be claimed in the transaction that "
                    + "writes the entity and the outbox row: call runOnce from a @Transactional service method whose "
                    + "transaction manager uses this DataSource");
        }
        UUID mfiId = TenantContext.require();
        Instant now = clock.now();
        int claimed = jdbc.update(CLAIM, mfiId, key, REQUEST_HASH, utc(now), utc(now.plus(retention)));
        if (claimed == 0) {
            String hash = jdbc.queryForObject(HASH, String.class, mfiId, key);
            if (!REQUEST_HASH.equals(hash)) {
                throw new ApiProblemException(409, ProblemCodes.IDEMPOTENCY_CONFLICT);
            }
            return false;
        }
        work.run();
        return true;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
