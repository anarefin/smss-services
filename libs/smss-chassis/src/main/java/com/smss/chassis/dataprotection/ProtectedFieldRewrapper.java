package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.SqlIdentifiers;
import com.smss.chassis.tenant.TenantContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Re-encrypts a protected column after the Vault key was rotated (FR-SHR-090), without downtime: old
 * key versions keep decrypting until every row is rewrapped, the keyed hash does not change (search
 * keeps working), and each row is updated in its own short statement, only if nobody changed it
 * meanwhile. Plaintext never leaves Vault. Runs for the MFI in {@link TenantContext} (RLS), so a
 * service calls it once per MFI, for example from a scheduled job.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#13")
public final class ProtectedFieldRewrapper {

    /** Largest batch accepted by {@link #rewrap}. */
    public static final int MAX_BATCH_SIZE = 10_000;

    private final DataSource dataSource;
    private final FieldProtector protector;

    /** @param dataSource the service's tenant-scoped {@code DataSource} ({@code TenantDataSource.wrap}) */
    public ProtectedFieldRewrapper(DataSource dataSource, FieldProtector protector) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.protector = Objects.requireNonNull(protector, "protector");
    }

    /**
     * Rewraps every row of {@code table} whose {@code <column>_key_version} is not the current key
     * version, {@code batchSize} rows per read, ordered by {@code idColumn}.
     *
     * @return number of rows re-encrypted
     * @throws com.smss.chassis.tenant.MissingTenantException without a tenant
     */
    public int rewrap(String table, String idColumn, String column, ProtectedField field, int batchSize) {
        TenantContext.require();
        Objects.requireNonNull(field, "field");
        if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("batchSize must be 1.." + MAX_BATCH_SIZE);
        }
        String t = SqlIdentifiers.require("table", table);
        String id = SqlIdentifiers.require("idColumn", idColumn);
        String c = ProtectedColumns.ciphertextColumn(column);
        String h = ProtectedColumns.hashColumn(column);
        String v = ProtectedColumns.keyVersionColumn(column);
        String target = protector.currentKeyVersion();
        String select = "SELECT " + id + ", " + c + ", " + h + ", " + v + " FROM " + t + " WHERE " + c
                + " IS NOT NULL AND " + v + " IS DISTINCT FROM ?";
        String first = select + " ORDER BY " + id + " LIMIT ?";
        String next = select + " AND " + id + " > ? ORDER BY " + id + " LIMIT ?";
        String update = "UPDATE " + t + " SET " + c + " = ?, " + v + " = ? WHERE " + id + " = ? AND " + c + " = ?";
        int total = 0;
        Object after = null;
        try (Connection conn = dataSource.getConnection()) {
            while (true) {
                List<Object[]> rows = read(conn, after == null ? first : next, target, after, batchSize);
                for (Object[] row : rows) {
                    ProtectedValue old = new ProtectedValue((String) row[1], (String) row[2], (String) row[3]);
                    ProtectedValue fresh = protector.rewrap(field, old);
                    try (PreparedStatement ps = conn.prepareStatement(update)) {
                        ps.setString(1, fresh.ciphertext());
                        ps.setString(2, fresh.keyVersion());
                        ps.setObject(3, row[0]);
                        ps.setString(4, old.ciphertext());
                        total += ps.executeUpdate();
                    }
                }
                if (rows.size() < batchSize) {
                    return total;
                }
                after = rows.getLast()[0];
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Re-encryption of " + t + "." + c + " failed: SQLState " + e.getSQLState(),
                    null);
        }
    }

    private static List<Object[]> read(Connection conn, String select, String target, Object after, int batchSize)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(select)) {
            int i = 1;
            ps.setString(i++, target);
            if (after != null) {
                ps.setObject(i++, after);
            }
            ps.setInt(i, batchSize);
            List<Object[]> rows = new ArrayList<>(batchSize);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new Object[] {rs.getObject(1), rs.getString(2), rs.getString(3), rs.getString(4)});
                }
            }
            return rows;
        }
    }
}
