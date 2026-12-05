package com.smss.chassis.outbox;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.MaintenanceSql;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.tenant.MaintenanceRole;
import java.util.List;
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
 * {@value TenantDataSource#TENANT_POLICY}). The {@link OutboxRetentionJob} (decision proposal G6)
 * reaches old rows of every MFI only through the {@link MaintenanceRole} function
 * {@value MaintenanceRole#OUTBOX_PURGE}: the outbox's only other policies are SELECT and DELETE
 * {@code TO} the service's maintenance role, which no service session can become. No policy reads a
 * session setting other than {@value TenantDataSource#TENANT_SETTING}.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0")
public final class OutboxTables {

    /** The outbox table, unqualified: resolved through the service role's {@code search_path}. */
    public static final String OUTBOX = "outbox";

    /** Last assigned {@code aggregate_seq} per (mfi_id, aggregate_id). */
    public static final String AGGREGATE_SEQ = "outbox_aggregate_seq";

    /** Pre-0.3.0 snapshot policies keyed on a session setting; the migration drops them. */
    private static final List<String> LEGACY_POLICIES = List.of("outbox_retention_read", "outbox_retention_delete");

    private OutboxTables() {
    }

    /**
     * Repeatable Flyway SQL creating {@code schema.outbox} and {@code schema.outbox_aggregate_seq} with
     * the §17.1 columns, the full §18.3 envelope and tenant-scoped RLS (FR-PLT-011), and gives the
     * maintenance role of the migrating role SELECT and DELETE on the outbox (see {@link MaintenanceRole};
     * fails when it was not provisioned).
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
                MaintenanceSql.tableAccess(s, OUTBOX, List.of("SELECT", "DELETE"), LEGACY_POLICIES));
    }
}
