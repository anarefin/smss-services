package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.MaintenanceSql;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * The per-service maintenance role through which the chassis's cross-tenant jobs (outbox and
 * idempotency retention, inbox gap sweep) reach rows of every MFI, instead of an RLS policy keyed on
 * a session setting that any tenantless session could set (FR-PLT-011/012).
 *
 * <p>For service role {@code svc} the role is {@code svc}{@value #ROLE_SUFFIX}: NOLOGIN, no
 * SUPERUSER/BYPASSRLS, and no role is ever granted membership in it, so no service session can
 * {@code SET ROLE} to it. It owns a schema of the same name holding {@code SECURITY DEFINER}
 * functions ({@value #OUTBOX_PURGE}, {@value #IDEMPOTENCY_PURGE}, {@value #INBOX_EXPIRED_GAPS}) that
 * only {@code svc} may execute; they refuse a tenant session, take the cutoff as an argument and
 * return only a count or the keys the job needs. The tables' migrations ({@code OutboxTables},
 * {@code IdempotencyTables}, {@code InboxTables}) grant the role access and add policies
 * ({@value #POLICY_PREFIX}{@code <command>}) {@code TO} that role only.
 *
 * <p>The functions bound their own work whatever the caller passes: the outbox cutoff must lie before
 * the database's {@code now()} minus a minimum retention fixed at provisioning, keys are purged only
 * once expired, gaps are returned only past a floor, {@code max_rows} has a hard ceiling, and
 * {@code target_schema} must be on the allowlist {@value #TARGET_SCHEMAS}.
 *
 * <p>Run {@link #provisioningSql} as a superuser once per database the service uses (the shared
 * database and every level-3 MFI database), before the service's Flyway migrations: a service role
 * has no CREATEROLE and cannot create it itself.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#02")
public final class MaintenanceRole {

    /** Appended to the service role to name its maintenance role and schema. */
    public static final String ROLE_SUFFIX = "_maintenance";

    /** Prefix of the policies created {@code TO} the maintenance role, followed by the command. */
    public static final String POLICY_PREFIX = "maintenance_";

    /** {@code outbox_purge(target_schema, cutoff, max_rows) -> integer}: deletes outbox rows older than cutoff. */
    public static final String OUTBOX_PURGE = "outbox_purge";

    /** {@code idempotency_purge(target_schema, cutoff, max_rows) -> integer}: deletes keys expired at cutoff. */
    public static final String IDEMPOTENCY_PURGE = "idempotency_purge";

    /** {@code inbox_expired_gaps(target_schema, cutoff) -> (mfi_id, consumer, event_id)}: held events to escalate. */
    public static final String INBOX_EXPIRED_GAPS = "inbox_expired_gaps";

    /**
     * {@code register_target_schema(target_schema) -> void}: adds a schema owned by the service role to
     * {@value #TARGET_SCHEMAS}; the table migrations call it. Any other schema raises.
     */
    public static final String REGISTER_TARGET_SCHEMA = "register_target_schema";

    /**
     * Allowlist table {@code <maintenance schema>.target_schemas(schema_name)}, owned by the maintenance
     * role: the only schemas the functions act on; any other {@code target_schema} raises.
     */
    public static final String TARGET_SCHEMAS = "target_schemas";

    /**
     * cdc-relay's delivery retry window (NFR-ARC-002: exponential backoff up to 24 hours, then dead
     * letter). The minimum outbox retention may never be shorter.
     */
    public static final Duration RELAY_RETRY_WINDOW = Duration.ofHours(24);

    /**
     * [Default] minimum outbox retention fixed at provisioning: {@value #OUTBOX_PURGE} raises for any
     * cutoff later than the database's {@code now()} minus this; configurable, never below
     * {@link #RELAY_RETRY_WINDOW}.
     */
    public static final Duration DEFAULT_MIN_OUTBOX_RETENTION = Duration.ofHours(48);

    /**
     * [Default] gap timeout floor fixed at provisioning: {@value #INBOX_EXPIRED_GAPS} returns only events
     * held before the database's {@code now()} minus this, whatever the cutoff; configurable. Keep it at
     * or below the shortest {@code GapPolicy.gapTimeout()} of the service.
     */
    public static final Duration DEFAULT_GAP_TIMEOUT_FLOOR = Duration.ofMinutes(1);

    /** Hard ceiling of {@code max_rows} per call (and of rows the gap function returns per call). */
    public static final int MAX_ROWS_CEILING = 10_000;

    private MaintenanceRole() {
    }

    /** The maintenance role (and schema) name of {@code serviceRole}. */
    public static String roleName(String serviceRole) {
        return MaintenanceSql.roleOf(serviceRole);
    }

    /**
     * Superuser SQL, repeatable: creates the maintenance role of {@code serviceRole} if missing,
     * resets its attributes, creates its schema and allowlist and (re)creates the maintenance functions,
     * with the [Default] {@link #DEFAULT_MIN_OUTBOX_RETENTION} and {@link #DEFAULT_GAP_TIMEOUT_FLOOR}.
     */
    public static String provisioningSql(String serviceRole) {
        return provisioningSql(serviceRole, DEFAULT_MIN_OUTBOX_RETENTION, DEFAULT_GAP_TIMEOUT_FLOOR);
    }

    /**
     * As {@link #provisioningSql(String)} with the bounds fixed into the functions, and
     * {@code targetSchemas} added to the allowlist (schemas already listed stay listed).
     *
     * @throws IllegalArgumentException when {@code minOutboxRetention} is below {@link #RELAY_RETRY_WINDOW},
     *         {@code gapTimeoutFloor} is not positive, or a name is not a plain SQL identifier
     */
    public static String provisioningSql(String serviceRole, Duration minOutboxRetention, Duration gapTimeoutFloor,
            String... targetSchemas) {
        Objects.requireNonNull(minOutboxRetention, "minOutboxRetention");
        Objects.requireNonNull(gapTimeoutFloor, "gapTimeoutFloor");
        if (minOutboxRetention.compareTo(RELAY_RETRY_WINDOW) < 0) {
            throw new IllegalArgumentException("minOutboxRetention must be at least the relay retry window "
                    + RELAY_RETRY_WINDOW + ": " + minOutboxRetention);
        }
        if (gapTimeoutFloor.isNegative() || gapTimeoutFloor.isZero()) {
            throw new IllegalArgumentException("gapTimeoutFloor must be positive: " + gapTimeoutFloor);
        }
        return MaintenanceSql.provisioning(serviceRole, minOutboxRetention, gapTimeoutFloor, List.of(targetSchemas));
    }
}
