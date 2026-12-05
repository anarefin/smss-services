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

    /** {@link OrderedInbox}: last processed aggregate_seq per (mfi_id, consumer, aggregate_id). Since 0.3.0. */
    public static final String AGGREGATE_SEQ = "inbox_aggregate_seq";

    /** {@link OrderedInbox}: events held until the missing aggregate_seq arrives. Since 0.3.0. */
    public static final String PARKED = "inbox_parked";

    /** Transaction-local setting the gap sweep sets to its cutoff instant (ISO-8601). */
    public static final String GAP_BEFORE_SETTING = "app.inbox_gap_before";

    /** Policy letting the gap sweep find held events past the gap timeout, without tenant. */
    public static final String GAP_SWEEP_READ_POLICY = "inbox_parked_gap_sweep_read";

    private InboxTables() {
    }

    /**
     * Repeatable Flyway SQL for {@link OrderedInbox} (§18.3 ordering, OI-17): {@code schema.inbox_aggregate_seq}
     * and {@code schema.inbox_parked}, both tenant-scoped with forced RLS (FR-PLT-011). The held-event
     * table has one more policy, {@value #GAP_SWEEP_READ_POLICY}: SELECT only, only on a connection with
     * no tenant and {@value #GAP_BEFORE_SETTING} set, and only rows held before that instant. Run it after
     * {@link #migrationSql}.
     */
    public static String orderingMigrationSql(String schema) {
        String s = SqlIdentifiers.require("schema", schema);
        String seq = s + "." + AGGREGATE_SEQ;
        String parked = s + "." + PARKED;
        String sweep = "nullif(current_setting('" + TenantDataSource.TENANT_SETTING + "', true), '') IS NULL"
                + " AND parked_at < nullif(current_setting('" + GAP_BEFORE_SETTING + "', true), '')::timestamptz";
        return String.join("\n",
                "CREATE TABLE IF NOT EXISTS " + seq + " (",
                "    mfi_id       uuid   NOT NULL,",
                "    consumer     text   NOT NULL,",
                "    aggregate_id text   NOT NULL,",
                "    last_seq     bigint NOT NULL,",
                "    PRIMARY KEY (mfi_id, consumer, aggregate_id)",
                ");",
                "CREATE TABLE IF NOT EXISTS " + parked + " (",
                "    mfi_id        uuid        NOT NULL,",
                "    consumer      text        NOT NULL,",
                "    event_id      uuid        NOT NULL,",
                "    aggregate_id  text        NOT NULL,",
                "    aggregate_seq bigint      NOT NULL,",
                "    envelope      jsonb       NOT NULL,",
                "    parked_at     timestamptz NOT NULL,",
                "    exception_id  uuid,",
                "    PRIMARY KEY (mfi_id, consumer, event_id)",
                ");",
                "CREATE INDEX IF NOT EXISTS " + PARKED + "_aggregate_idx ON " + parked
                        + " (mfi_id, consumer, aggregate_id, aggregate_seq);",
                "CREATE INDEX IF NOT EXISTS " + PARKED + "_parked_at_idx ON " + parked + " (parked_at)"
                        + " WHERE exception_id IS NULL;",
                TenantDataSource.rlsMigrationSql(s, AGGREGATE_SEQ),
                TenantDataSource.rlsMigrationSql(s, PARKED),
                "DROP POLICY IF EXISTS " + GAP_SWEEP_READ_POLICY + " ON " + parked + ";",
                "CREATE POLICY " + GAP_SWEEP_READ_POLICY + " ON " + parked + " FOR SELECT USING (" + sweep + ");");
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
