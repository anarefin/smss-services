package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import java.util.Objects;
import java.util.UUID;

/**
 * Where an MFI's data lives for the calling service, as resolved from the tenant directory
 * (FR-PLT-010). The directory adapter of each service maps institution-iam's directory entry onto it.
 *
 * @param level    tenancy level
 * @param database logical name of the MFI's own database (level 3 only), else {@code null}
 * @param schema   the MFI's own schema for this service (required at level 2, optional at level 3
 *                 where {@code null} means the service's default schema), {@code null} at level 1
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#02")
public record TenantPlacement(UUID mfiId, TenancyLevel level, String database, String schema) {

    public TenantPlacement {
        Objects.requireNonNull(mfiId, "mfiId");
        Objects.requireNonNull(level, "level");
        switch (level) {
            case POOLED -> {
                if (database != null || schema != null) {
                    throw new IllegalArgumentException("level 1 placement has no own database or schema");
                }
            }
            case DEDICATED_SCHEMA -> {
                if (database != null) {
                    throw new IllegalArgumentException("level 2 placement has no own database");
                }
                SqlIdentifiers.require("schema", schema);
            }
            case DEDICATED_DATABASE -> {
                SqlIdentifiers.require("database", database);
                if (schema != null) {
                    SqlIdentifiers.require("schema", schema);
                }
            }
        }
    }

    /** Level 1 placement. */
    public static TenantPlacement pooled(UUID mfiId) {
        return new TenantPlacement(mfiId, TenancyLevel.POOLED, null, null);
    }

    /** Level 2 placement in {@code schema}. */
    public static TenantPlacement dedicatedSchema(UUID mfiId, String schema) {
        return new TenantPlacement(mfiId, TenancyLevel.DEDICATED_SCHEMA, null, schema);
    }

    /** Level 3 placement in {@code database}, service's default schema. */
    public static TenantPlacement dedicatedDatabase(UUID mfiId, String database) {
        return new TenantPlacement(mfiId, TenancyLevel.DEDICATED_DATABASE, database, null);
    }
}
