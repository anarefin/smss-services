package com.smss.chassis.inbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.tenant.TenantDataSource;

/**
 * The inbox table every consuming service schema has (§17.1, D-30) and the Flyway SQL that creates it.
 *
 * <p>{@value #INBOX} holds one row per (consumer, event_id) the service has processed: the §17.1
 * columns {@code consumer}, {@code event_id}, {@code processed_at}, plus {@code mfi_id} (the envelope's
 * tenant). It is tenant-scoped ({@code mfi_id uuid NOT NULL}, RLS forced, policy
 * {@value TenantDataSource#TENANT_POLICY}); the primary key {@code (mfi_id, consumer, event_id)} starts
 * with {@code mfi_id} (§17.1) and makes a redelivery a no-op.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#05")
public final class InboxTables {

    /** The inbox table, unqualified: resolved through the service role's {@code search_path}. */
    public static final String INBOX = "inbox";

    private InboxTables() {
    }

    /** Repeatable Flyway SQL creating {@code schema.inbox} with tenant-scoped RLS (FR-PLT-011). */
    public static String migrationSql(String schema) {
        String s = SqlIdentifiers.require("schema", schema);
        String inbox = s + "." + INBOX;
        return String.join("\n",
                "CREATE TABLE IF NOT EXISTS " + inbox + " (",
                "    mfi_id       uuid        NOT NULL,",
                "    consumer     text        NOT NULL,",
                "    event_id     uuid        NOT NULL,",
                "    processed_at timestamptz NOT NULL,",
                "    PRIMARY KEY (mfi_id, consumer, event_id)",
                ");",
                TenantDataSource.rlsMigrationSql(s, INBOX));
    }
}
