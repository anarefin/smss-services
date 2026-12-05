package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.MaintenanceSql;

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

    private MaintenanceRole() {
    }

    /** The maintenance role (and schema) name of {@code serviceRole}. */
    public static String roleName(String serviceRole) {
        return MaintenanceSql.roleOf(serviceRole);
    }

    /**
     * Superuser SQL, repeatable: creates the maintenance role of {@code serviceRole} if missing,
     * resets its attributes, creates its schema and (re)creates the maintenance functions.
     */
    public static String provisioningSql(String serviceRole) {
        return MaintenanceSql.provisioning(serviceRole);
    }
}
