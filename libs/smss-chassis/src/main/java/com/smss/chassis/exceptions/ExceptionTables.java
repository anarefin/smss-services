package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.tenant.TenantDataSource;

/**
 * The table in which a service keeps the exceptions it raised (D-04) and the Flyway SQL that creates it.
 *
 * <p>{@value #RAISED_EXCEPTION} holds one row per exception the service raised through
 * {@link ExceptionPublisher}: the fields exception.Resolved repeats (type, source service and record),
 * when it was raised and resolved, and the last status exceptions-recon reported in
 * exceptions.StatusChanged ({@link ExceptionStatusHandler}). Tenant-scoped ({@code mfi_id uuid NOT NULL},
 * RLS forced, policy {@value TenantDataSource#TENANT_POLICY}); primary key {@code (mfi_id, exception_id)}.
 * It needs the outbox tables ({@link com.smss.chassis.outbox.OutboxTables}) next to it.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#10")
public final class ExceptionTables {

    /** The raised-exception table, unqualified: resolved through the service role's {@code search_path}. */
    public static final String RAISED_EXCEPTION = "raised_exception";

    private ExceptionTables() {
    }

    /** Repeatable Flyway SQL creating {@code schema.raised_exception} with tenant-scoped RLS (FR-PLT-011). */
    public static String migrationSql(String schema) {
        String s = SqlIdentifiers.require("schema", schema);
        String t = s + "." + RAISED_EXCEPTION;
        return String.join("\n",
                "CREATE TABLE IF NOT EXISTS " + t + " (",
                "    mfi_id             uuid        NOT NULL,",
                "    exception_id       uuid        NOT NULL,",
                "    type               text        NOT NULL,",
                "    source_service     text        NOT NULL,",
                "    source_record_type text        NOT NULL,",
                "    source_record_id   text        NOT NULL,",
                "    raised_at          timestamptz NOT NULL,",
                "    resolved_at        timestamptz,",
                "    status             text,",
                "    status_at          timestamptz,",
                "    PRIMARY KEY (mfi_id, exception_id)",
                ");",
                TenantDataSource.rlsMigrationSql(s, RAISED_EXCEPTION));
    }
}
