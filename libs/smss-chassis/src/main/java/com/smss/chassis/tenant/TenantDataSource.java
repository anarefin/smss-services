package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.NotYetImplementedException;
import com.smss.chassis.Stability;
import javax.sql.DataSource;

/**
 * Tenant-scoped connections for JPA and JdbcTemplate alike (FR-PLT-010/011, D-28): every connection
 * handed out has {@value #TENANT_SETTING} set from {@link TenantContext} before the first statement
 * and cleared when it goes back to the pool.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#02")
public final class TenantDataSource {

    /** PostgreSQL setting the RLS policies read: {@code mfi_id = current_setting('app.mfi_id')::uuid}. */
    public static final String TENANT_SETTING = "app.mfi_id";

    private TenantDataSource() {
    }

    /** Wraps the service's pool so every connection is tenant-scoped. */
    public static DataSource wrap(DataSource target) {
        throw new NotYetImplementedException("tenant", "smss-chassis#02", "TenantDataSource.wrap");
    }

    /**
     * SQL that adds the FR-PLT-011 RLS policy and FORCE ROW LEVEL SECURITY to {@code schema.table}
     * (which must already have {@code mfi_id uuid NOT NULL}), for use in a Flyway migration.
     */
    public static String rlsMigrationSql(String schema, String table) {
        throw new NotYetImplementedException("tenant", "smss-chassis#02", "TenantDataSource.rlsMigrationSql");
    }
}
