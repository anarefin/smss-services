package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;

/**
 * Column convention for a protected field (FR-SHR-090): a field {@code nida} is stored as
 * {@code nida_ciphertext}, {@code nida_hash} and {@code nida_key_version}, the three parts of a
 * {@link ProtectedValue}. There is no plaintext column.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#13")
public final class ProtectedColumns {

    private ProtectedColumns() {
    }

    /** {@code <column>_ciphertext}: {@link ProtectedValue#ciphertext()}. */
    public static String ciphertextColumn(String column) {
        return SqlIdentifiers.require("column", SqlIdentifiers.require("column", column) + "_ciphertext");
    }

    /** {@code <column>_hash}: {@link ProtectedValue#keyedHash()}, searched by exact value. */
    public static String hashColumn(String column) {
        return SqlIdentifiers.require("column", SqlIdentifiers.require("column", column) + "_hash");
    }

    /** {@code <column>_key_version}: {@link ProtectedValue#keyVersion()}, drives re-encryption. */
    public static String keyVersionColumn(String column) {
        return SqlIdentifiers.require("column", SqlIdentifiers.require("column", column) + "_key_version");
    }

    /**
     * Repeatable Flyway SQL that adds the three columns of {@code column} to a tenant-scoped table (run
     * it after {@code TenantDataSource.rlsMigrationSql}): a check that the ciphertext column only ever
     * holds Vault transit ciphertext, and an index on {@code (mfi_id, <column>_hash)} for exact-match search.
     */
    public static String migrationSql(String schema, String table, String column) {
        String t = SqlIdentifiers.require("schema", schema) + "." + SqlIdentifiers.require("table", table);
        String c = ciphertextColumn(column);
        String h = hashColumn(column);
        String v = keyVersionColumn(column);
        String check = SqlIdentifiers.require("constraint", table + "_" + column + "_encrypted");
        String index = SqlIdentifiers.require("index", table + "_" + column + "_hash_idx");
        return String.join("\n",
                "ALTER TABLE " + t + " ADD COLUMN IF NOT EXISTS " + c + " text, ADD COLUMN IF NOT EXISTS " + h
                        + " text, ADD COLUMN IF NOT EXISTS " + v + " text;",
                "ALTER TABLE " + t + " DROP CONSTRAINT IF EXISTS " + check + ";",
                "ALTER TABLE " + t + " ADD CONSTRAINT " + check + " CHECK (" + c + " IS NULL OR (" + c
                        + " LIKE 'vault:v%' AND " + h + " IS NOT NULL AND " + v + " IS NOT NULL));",
                "CREATE INDEX IF NOT EXISTS " + index + " ON " + t + " (mfi_id, " + h + ");");
    }
}
