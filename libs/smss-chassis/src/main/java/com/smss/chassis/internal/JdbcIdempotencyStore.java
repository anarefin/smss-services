package com.smss.chassis.internal;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.idempotency.IdempotencyStore;
import com.smss.chassis.idempotency.IdempotencyTables;
import com.smss.chassis.idempotency.StoredResponse;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import com.smss.chassis.tenant.TenantContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;

/**
 * Not public API. {@link IdempotencyStore#jdbc}: rows in {@link IdempotencyTables#IDEMPOTENCY_KEY},
 * each operation on its own connection and transaction (never the caller's).
 */
public final class JdbcIdempotencyStore implements IdempotencyStore {

    private static final String T = IdempotencyTables.IDEMPOTENCY_KEY;

    // Claims the key: inserts it, or takes over an expired row. A concurrent claim of the same key
    // waits on the primary key until the first transaction ends; a live row is left as it is (0 rows).
    private static final String CLAIM = "INSERT INTO " + T + " AS k (mfi_id, idempotency_key, request_hash,"
            + " status, content_type, body, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
            + " ON CONFLICT (mfi_id, idempotency_key) DO UPDATE SET request_hash = EXCLUDED.request_hash,"
            + " status = EXCLUDED.status, content_type = EXCLUDED.content_type, body = EXCLUDED.body,"
            + " created_at = EXCLUDED.created_at, expires_at = EXCLUDED.expires_at"
            + " WHERE k.expires_at <= EXCLUDED.created_at";

    private static final String SELECT = "SELECT request_hash, status, content_type, body FROM " + T
            + " WHERE mfi_id = ? AND idempotency_key = ? AND expires_at > ?";

    private static final String COMPLETE = "UPDATE " + T + " SET status = ?, content_type = ?, body = ?"
            + " WHERE mfi_id = ? AND idempotency_key = ?";

    private final DataSource dataSource;
    private final SmssClock clock;
    private final Duration retention;

    public JdbcIdempotencyStore(DataSource dataSource, SmssClock clock, Duration retention) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.retention = Objects.requireNonNull(retention, "retention");
        if (retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("retention must be positive: " + retention);
        }
    }

    @Override
    public Optional<StoredResponse> find(UUID key, String requestHash) {
        check(key, requestHash);
        UUID mfiId = TenantContext.require();
        return inTransaction(c -> Optional.ofNullable(readLive(c, mfiId, key, requestHash, now())));
    }

    @Override
    public void save(UUID key, String requestHash, StoredResponse response) {
        check(key, requestHash);
        Objects.requireNonNull(response, "response");
        UUID mfiId = TenantContext.require();
        inTransaction(c -> {
            Instant now = now();
            if (!claim(c, mfiId, key, requestHash, response, now)) {
                readLive(c, mfiId, key, requestHash, now); // conflict check only
            }
            return null;
        });
    }

    @Override
    public StoredResponse runOnce(UUID key, String requestHash, Supplier<StoredResponse> handler) {
        check(key, requestHash);
        Objects.requireNonNull(handler, "handler");
        UUID mfiId = TenantContext.require();
        return inTransaction(c -> {
            Instant now = now();
            if (!claim(c, mfiId, key, requestHash, null, now)) {
                StoredResponse stored = readLive(c, mfiId, key, requestHash, now);
                if (stored == null) {
                    throw new IllegalStateException("Idempotency key row without a stored response");
                }
                return stored;
            }
            StoredResponse response = Objects.requireNonNull(handler.get(), "handler response");
            if (response.status() >= 500) {
                c.rollback(); // not stored: a retry runs the handler again
                return response;
            }
            try (PreparedStatement ps = c.prepareStatement(COMPLETE)) {
                ps.setInt(1, response.status());
                ps.setString(2, response.contentType());
                ps.setBytes(3, response.body());
                ps.setObject(4, mfiId);
                ps.setObject(5, key);
                ps.executeUpdate();
            }
            return response;
        });
    }

    private boolean claim(Connection c, UUID mfiId, UUID key, String hash, StoredResponse response, Instant now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(CLAIM)) {
            ps.setObject(1, mfiId);
            ps.setObject(2, key);
            ps.setString(3, hash);
            if (response == null) {
                ps.setNull(4, java.sql.Types.INTEGER);
                ps.setNull(5, java.sql.Types.VARCHAR);
                ps.setNull(6, java.sql.Types.BINARY);
            } else {
                ps.setInt(4, response.status());
                ps.setString(5, response.contentType());
                ps.setBytes(6, response.body());
            }
            ps.setObject(7, utc(now));
            ps.setObject(8, utc(now.plus(retention)));
            return ps.executeUpdate() == 1;
        }
    }

    /** The live row's response (null when there is no live row); conflict when the hash differs. */
    private static StoredResponse readLive(Connection c, UUID mfiId, UUID key, String hash, Instant now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT)) {
            ps.setObject(1, mfiId);
            ps.setObject(2, key);
            ps.setObject(3, utc(now));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                if (!hash.equals(rs.getString(1))) {
                    throw new ApiProblemException(409, ProblemCodes.IDEMPOTENCY_CONFLICT);
                }
                int status = rs.getInt(2);
                return rs.wasNull() ? null : new StoredResponse(status, rs.getString(3), rs.getBytes(4));
            }
        }
    }

    private interface Work<T> {
        T run(Connection c) throws SQLException;
    }

    private <T> T inTransaction(Work<T> work) {
        try (Connection c = dataSource.getConnection()) {
            boolean autoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException | Error e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("idempotency store failed: " + e.getMessage(), e);
        }
    }

    private Instant now() {
        return clock.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static void check(UUID key, String requestHash) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(requestHash, "requestHash");
    }

    @Override
    public String toString() {
        return "JdbcIdempotencyStore[retention=" + retention + "]";
    }
}
