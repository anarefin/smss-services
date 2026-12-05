package com.smss.chassis.outbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.tenant.TenantDataSource;

/**
 * The outbox tables every service schema has (§17.1, D-30) and the Flyway SQL that creates them.
 *
 * <p>{@value #OUTBOX} holds one row per event with every §18.3 envelope field as a column under its
 * wire name, except {@code id}, which is the envelope's {@code event_id} (§17.1 names the primary key
 * {@code id}). Debezium (cdc-relay) captures the inserts. {@value #AGGREGATE_SEQ} keeps the last
 * {@code aggregate_seq} per aggregate so the sequence has no gaps even after old outbox rows are
 * deleted; it is never cleaned up.
 *
 * <p>Both tables are tenant-scoped ({@code mfi_id uuid NOT NULL}, RLS forced, policy
 * {@value TenantDataSource#TENANT_POLICY}). The outbox has two more policies for the
 * {@link OutboxRetentionJob} (decision proposal G6), {@value #RETENTION_READ_POLICY} and
 * {@value #RETENTION_DELETE_POLICY}: they apply only on a connection with no tenant set and
 * {@value #PURGE_BEFORE_SETTING} set, and then only to rows that occurred before that instant.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0")
public final class OutboxTables {

    /** The outbox table, unqualified: resolved through the service role's {@code search_path}. */
    public static final String OUTBOX = "outbox";

    /** Last assigned {@code aggregate_seq} per (mfi_id, aggregate_id). */
    public static final String AGGREGATE_SEQ = "outbox_aggregate_seq";

    /** Transaction-local setting the retention job sets to the cutoff instant (ISO-8601). */
    public static final String PURGE_BEFORE_SETTING = "app.outbox_purge_before";

    /** Policy letting the retention job select rows past retention, without tenant. */
    public static final String RETENTION_READ_POLICY = "outbox_retention_read";

    /** Policy letting the retention job delete rows past retention, without tenant. */
    public static final String RETENTION_DELETE_POLICY = "outbox_retention_delete";

    private static final String RETENTION_PREDICATE =
            "nullif(current_setting('" + TenantDataSource.TENANT_SETTING + "', true), '') IS NULL"
                    + " AND occurred_at < nullif(current_setting('" + PURGE_BEFORE_SETTING + "', true), '')::timestamptz";

    private OutboxTables() {
    }

    /**
     * Repeatable Flyway SQL creating {@code schema.outbox} and {@code schema.outbox_aggregate_seq} with
     * the §17.1 columns, the full §18.3 envelope and tenant-scoped RLS (FR-PLT-011).
     */
    public static String migrationSql(String schema) {
        String s = SqlIdentifiers.require("schema", schema);
        String outbox = s + "." + OUTBOX;
        String seq = s + "." + AGGREGATE_SEQ;
        return String.join("\n",
                "CREATE TABLE IF NOT EXISTS " + outbox + " (",
                "    id              uuid        PRIMARY KEY,",
                "    mfi_id          uuid        NOT NULL,",
                "    aggregate_type  text        NOT NULL,",
                "    aggregate_id    text        NOT NULL,",
                "    aggregate_seq   bigint      NOT NULL CHECK (aggregate_seq >= 1),",
                "    event_type      text        NOT NULL,",
                "    event_version   int         NOT NULL CHECK (event_version >= 1),",
                "    source          text        NOT NULL,",
                "    occurred_at     timestamptz NOT NULL,",
                "    value_date      date,",
                "    correlation_id  text,",
                "    idempotency_key text,",
                "    payload         jsonb       NOT NULL,",
                "    UNIQUE (mfi_id, aggregate_id, aggregate_seq)",
                ");",
                "CREATE INDEX IF NOT EXISTS " + OUTBOX + "_occurred_at_idx ON " + outbox + " (occurred_at);",
                "CREATE TABLE IF NOT EXISTS " + seq + " (",
                "    mfi_id        uuid   NOT NULL,",
                "    aggregate_id  text   NOT NULL,",
                "    last_seq      bigint NOT NULL,",
                "    PRIMARY KEY (mfi_id, aggregate_id)",
                ");",
                TenantDataSource.rlsMigrationSql(s, OUTBOX),
                TenantDataSource.rlsMigrationSql(s, AGGREGATE_SEQ),
                "DROP POLICY IF EXISTS " + RETENTION_READ_POLICY + " ON " + outbox + ";",
                "DROP POLICY IF EXISTS " + RETENTION_DELETE_POLICY + " ON " + outbox + ";",
                "CREATE POLICY " + RETENTION_READ_POLICY + " ON " + outbox + " FOR SELECT USING (" + RETENTION_PREDICATE + ");",
                "CREATE POLICY " + RETENTION_DELETE_POLICY + " ON " + outbox + " FOR DELETE USING (" + RETENTION_PREDICATE + ");");
    }
}
