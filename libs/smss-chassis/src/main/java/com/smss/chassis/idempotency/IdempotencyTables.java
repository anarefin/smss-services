package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.MaintenanceSql;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.tenant.MaintenanceRole;
import java.util.List;
import com.smss.chassis.tenant.TenantDataSource;

/**
 * The Idempotency-Key table of a service schema (§18.1) and the Flyway SQL that creates it.
 *
 * <p>{@value #IDEMPOTENCY_KEY} holds one row per (mfi_id, idempotency_key): the request hash, the
 * stored response (status, content type, body) and {@code created_at} / {@code expires_at}. It is
 * tenant-scoped ({@code mfi_id uuid NOT NULL}, RLS forced, policy {@value TenantDataSource#TENANT_POLICY}),
 * so a key is scoped per MFI. The {@link IdempotencyRetentionJob} reaches expired rows of every MFI
 * only through the {@link MaintenanceRole} function {@value MaintenanceRole#IDEMPOTENCY_PURGE}; the
 * table's only other policies are SELECT and DELETE {@code TO} the service's maintenance role.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#06")
public final class IdempotencyTables {

    /** The table, unqualified: resolved through the service role's {@code search_path}. */
    public static final String IDEMPOTENCY_KEY = "idempotency_key";

    /** Pre-0.3.0 snapshot policies keyed on a session setting; the migration drops them. */
    private static final List<String> LEGACY_POLICIES =
            List.of("idempotency_retention_read", "idempotency_retention_delete");

    private IdempotencyTables() {
    }

    /**
     * Repeatable Flyway SQL creating {@code schema.idempotency_key} with tenant-scoped RLS (FR-PLT-011)
     * and SELECT/DELETE for the maintenance role of the migrating role (see {@link MaintenanceRole}).
     */
    public static String migrationSql(String schema) {
        String s = SqlIdentifiers.require("schema", schema);
        String t = s + "." + IDEMPOTENCY_KEY;
        return String.join("\n",
                "CREATE TABLE IF NOT EXISTS " + t + " (",
                "    mfi_id          uuid        NOT NULL,",
                "    idempotency_key uuid        NOT NULL,",
                "    request_hash    text        NOT NULL,",
                "    status          int         CHECK (status BETWEEN 100 AND 599),",
                "    content_type    text,",
                "    body            bytea,",
                "    created_at      timestamptz NOT NULL,",
                "    expires_at      timestamptz NOT NULL,",
                "    PRIMARY KEY (mfi_id, idempotency_key)",
                ");",
                "CREATE INDEX IF NOT EXISTS " + IDEMPOTENCY_KEY + "_expires_at_idx ON " + t + " (expires_at);",
                TenantDataSource.rlsMigrationSql(s, IDEMPOTENCY_KEY),
                MaintenanceSql.tableAccess(s, IDEMPOTENCY_KEY, List.of("SELECT", "DELETE"), LEGACY_POLICIES));
    }
}
