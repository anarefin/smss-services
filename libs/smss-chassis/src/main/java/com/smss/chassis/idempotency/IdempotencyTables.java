package com.smss.chassis.idempotency;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.tenant.TenantDataSource;

/**
 * The Idempotency-Key table of a service schema (§18.1) and the Flyway SQL that creates it.
 *
 * <p>{@value #IDEMPOTENCY_KEY} holds one row per (mfi_id, idempotency_key): the request hash, the
 * stored response (status, content type, body) and {@code created_at} / {@code expires_at}. It is
 * tenant-scoped ({@code mfi_id uuid NOT NULL}, RLS forced, policy {@value TenantDataSource#TENANT_POLICY}),
 * so a key is scoped per MFI. Two more policies, {@value #RETENTION_READ_POLICY} and
 * {@value #RETENTION_DELETE_POLICY}, let the {@link IdempotencyRetentionJob} reach expired rows: only on
 * a connection with no tenant and {@value #PURGE_BEFORE_SETTING} set, and only rows expired before it.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#06")
public final class IdempotencyTables {

    /** The table, unqualified: resolved through the service role's {@code search_path}. */
    public static final String IDEMPOTENCY_KEY = "idempotency_key";

    /** Transaction-local setting the retention job sets to the cutoff instant (ISO-8601). */
    public static final String PURGE_BEFORE_SETTING = "app.idempotency_purge_before";

    /** Policy letting the retention job select expired rows, without tenant. */
    public static final String RETENTION_READ_POLICY = "idempotency_retention_read";

    /** Policy letting the retention job delete expired rows, without tenant. */
    public static final String RETENTION_DELETE_POLICY = "idempotency_retention_delete";

    private static final String RETENTION_PREDICATE =
            "nullif(current_setting('" + TenantDataSource.TENANT_SETTING + "', true), '') IS NULL"
                    + " AND expires_at <= nullif(current_setting('" + PURGE_BEFORE_SETTING + "', true), '')::timestamptz";

    private IdempotencyTables() {
    }

    /** Repeatable Flyway SQL creating {@code schema.idempotency_key} with tenant-scoped RLS (FR-PLT-011). */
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
                "DROP POLICY IF EXISTS " + RETENTION_READ_POLICY + " ON " + t + ";",
                "DROP POLICY IF EXISTS " + RETENTION_DELETE_POLICY + " ON " + t + ";",
                "CREATE POLICY " + RETENTION_READ_POLICY + " ON " + t + " FOR SELECT USING (" + RETENTION_PREDICATE + ");",
                "CREATE POLICY " + RETENTION_DELETE_POLICY + " ON " + t + " FOR DELETE USING (" + RETENTION_PREDICATE + ");");
    }
}
