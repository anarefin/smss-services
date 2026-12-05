package com.smss.chassis.dataprotection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantDataSource;
import com.smss.chassis.testing.RlsTestHarness;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * FR-SHR-090 (smss-chassis#13) on real PostgreSQL with RLS on and a real Vault loaded by the Compose
 * bootstrap: NIDA number, phone and date of birth are encrypted before they reach the database, found
 * by exact value through a keyed hash, scoped to the caller's MFI, and re-encrypted after a key rotation
 * while reads and searches keep working. Requires Docker; it does not skip.
 */
class FieldEncryptionTest {

    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-0000000013aa");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-0000000013bb");
    private static final String SCHEMA = "chassis_fle_test";

    private static RlsTestHarness pg;
    private static DataSource service;
    private static FieldProtector protector;

    @BeforeAll
    static void databaseAndVault() {
        pg = RlsTestHarness.shared();
        String role = pg.createServiceSchema(SCHEMA);
        pg.execute(role, "CREATE TABLE " + SCHEMA + ".member (id uuid PRIMARY KEY, name text NOT NULL);"
                + TenantDataSource.rlsMigrationSql(SCHEMA, "member")
                + ProtectedColumns.migrationSql(SCHEMA, "member", "nida")
                + ProtectedColumns.migrationSql(SCHEMA, "member", "phone")
                + ProtectedColumns.migrationSql(SCHEMA, "member", "date_of_birth"));
        service = TenantDataSource.wrap(pg.serviceDataSource(role));
        // Only the Vault address and a token with the service policy: key names come from Vault.
        protector = FieldProtector.vault(VaultTestSupport.address(), VaultTestSupport.serviceToken());
    }

    @Test
    void FR_SHR_090_memberSavedWithNidaIsFoundByThatNumberAndTheStoredColumnIsCiphertext() throws SQLException {
        String nida = "19850312-14231-00001-27";
        UUID id = TenantContext.callAs(MFI_A, () -> saveMember("Asha Mwakyusa", nida, "+255 754 123 456", "1985-03-12"));

        List<UUID> found = TenantContext.callAs(MFI_A, () -> findByNida(nida));
        assertEquals(List.of(id), found);

        String stored = adminRead("nida_ciphertext", id);
        assertTrue(stored.startsWith("vault:v"), "ciphertext from Vault transit");
        assertFalse(stored.contains("19850312"), "no plaintext in the column");
        ProtectedValue value = TenantContext.callAs(MFI_A, () -> load(id, "nida"));
        assertEquals("198503121423100001" + "27", protector.reveal(ProtectedField.NIDA_NUMBER, value));
    }

    @Test
    void FR_SHR_090_protectedFieldsAreStoredEncryptedSoADirectDatabaseReadShowsNoPlaintext() throws SQLException {
        UUID id = TenantContext.callAs(MFI_A, () -> saveMember("Baraka Said", "19900101-11111-22222-33",
                "+255 713 987 654", "1990-01-01"));

        try (Connection c = pg.adminDataSource().getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM " + SCHEMA + ".member WHERE id = ?")) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                StringBuilder row = new StringBuilder();
                for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                    row.append(rs.getString(i)).append('|');
                }
                String all = row.toString();
                for (String plain : List.of("19900101", "1111122222", "713987654", "713 987 654", "1990-01-01")) {
                    assertFalse(all.contains(plain), "plaintext " + plain + " in the row");
                }
            }
        }
        ProtectedValue phone = TenantContext.callAs(MFI_A, () -> load(id, "phone"));
        ProtectedValue dob = TenantContext.callAs(MFI_A, () -> load(id, "date_of_birth"));
        assertEquals("+255713987654", protector.reveal(ProtectedField.PHONE, phone));
        assertEquals("1990-01-01", protector.reveal(ProtectedField.DATE_OF_BIRTH, dob));
    }

    @Test
    void FR_SHR_090_theDatabaseRefusesPlaintextInAProtectedColumn() {
        TenantContext.runAs(MFI_A, () -> {
            try (Connection c = service.getConnection();
                 PreparedStatement ps = c.prepareStatement("INSERT INTO member (id, mfi_id, name, nida_ciphertext,"
                         + " nida_hash, nida_key_version) VALUES (?, ?, 'x', '19850312142310000127', 'h', 'v1')")) {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, MFI_A);
                SQLException e = assertThrows(SQLException.class, ps::executeUpdate);
                assertEquals("23514", e.getSQLState(), "check_violation");
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        });
        assertThrows(IllegalArgumentException.class,
                () -> ProtectedColumns.migrationSql(SCHEMA, "member", "nida; DROP TABLE member"));
    }

    @Test
    void FR_SHR_090_exactMatchSearchUsesTheKeyedHashAndReturnsOnlyTheCallersMfiRows() {
        String nida = "20000229-55555-66666-77";
        UUID a = TenantContext.callAs(MFI_A, () -> saveMember("In MFI A", nida, "+255700000001", "2000-02-29"));
        UUID b = TenantContext.callAs(MFI_B, () -> saveMember("In MFI B", nida, "+255700000002", "2000-02-29"));

        assertEquals(List.of(a), TenantContext.callAs(MFI_A, () -> findByNida(nida)));
        assertEquals(List.of(b), TenantContext.callAs(MFI_B, () -> findByNida(nida)));
        // The same number written another way is the same value; another number is not.
        assertEquals(List.of(a), TenantContext.callAs(MFI_A, () -> findByNida("20000229 55555 66666 77")));
        assertEquals(List.of(), TenantContext.callAs(MFI_A, () -> findByNida("20000229-55555-66666-78")));
        // No tenant: zero rows, not every MFI's.
        assertEquals(List.of(), findByNida(nida));
    }

    @Test
    void FR_SHR_090_theKeyedHashIsStableAndNeverThePlainDigest() {
        String h1 = protector.searchHash(ProtectedField.PHONE, "+255 754 000 111");
        String h2 = protector.searchHash(ProtectedField.PHONE, "+255754000111");
        assertEquals(h1, h2);
        assertFalse(h1.contains("255754000111"));
        // Domain separated per field: the same text under another field hashes differently.
        assertNotEquals(protector.searchHash(ProtectedField.NIDA_NUMBER, "255754000111"),
                protector.searchHash(ProtectedField.PHONE, "255754000111"));
        // Encryption is randomised: two encryptions of the same value differ, their hashes do not.
        ProtectedValue p1 = protector.protect(ProtectedField.PHONE, "+255754000111");
        ProtectedValue p2 = protector.protect(ProtectedField.PHONE, "+255754000111");
        assertNotEquals(p1.ciphertext(), p2.ciphertext());
        assertEquals(p1.keyedHash(), p2.keyedHash());
        assertEquals(h1, p1.keyedHash());
    }

    @Test
    void FR_SHR_090_theScopedTokenIsReadFromVaultTokenFileAndReReadWhenItChangesOrOn403(@TempDir Path dir)
            throws IOException {
        Path file = dir.resolve("token");
        Files.writeString(file, VaultTestSupport.serviceToken() + "\n");
        FieldProtector fromFile = FieldProtector.vault(VaultTestSupport.address(), file);
        String hash = fromFile.searchHash(ProtectedField.PHONE, "+255700000111");
        assertEquals(protector.searchHash(ProtectedField.PHONE, "+255700000111"), hash);

        // The file changes (rotated to a token Vault refuses): the next call reads it and fails with 403.
        String revoked = "r".repeat(VaultTestSupport.serviceToken().length());
        Files.writeString(file, revoked);
        Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2026-01-01T00:00:00Z")));
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> fromFile.searchHash(ProtectedField.PHONE, "+255700000111"));
        assertTrue(e.getMessage().contains("403"), e.getMessage());
        assertFalse(e.getMessage().contains(revoked), "never prints the token");

        // Rotated back with the same size and modification time, so change detection misses it: the 403
        // makes the protector re-read the file and retry once.
        Files.writeString(file, VaultTestSupport.serviceToken());
        Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2026-01-01T00:00:00Z")));
        assertEquals(hash, fromFile.searchHash(ProtectedField.PHONE, "+255700000111"));
        assertThrows(IllegalStateException.class,
                () -> FieldProtector.vault(VaultTestSupport.address(), dir.resolve("missing")));
    }

    @Test
    void FR_SHR_090_keysComeFromVaultSoWithoutVaultAccessNothingIsProtected() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> FieldProtector.vault(VaultTestSupport.address(), "not-a-vault-token"));
        assertTrue(e.getMessage().contains("403"), e.getMessage());
        assertFalse(e.getMessage().contains("not-a-vault-token"), "never prints the token");
    }

    @Test
    void FR_SHR_090_untrustedInputIsBoundedAndNeverEchoed() {
        String huge = "9".repeat(100_000);
        IllegalArgumentException tooLong = assertThrows(IllegalArgumentException.class,
                () -> protector.searchHash(ProtectedField.NIDA_NUMBER, huge));
        assertFalse(tooLong.getMessage().contains("99999"), tooLong.getMessage());
        assertThrows(IllegalArgumentException.class, () -> protector.protect(ProtectedField.PHONE, "call me"));
        assertThrows(IllegalArgumentException.class, () -> protector.protect(ProtectedField.DATE_OF_BIRTH, "1990-02-30"));
        assertThrows(IllegalArgumentException.class, () -> protector.protect(ProtectedField.DATE_OF_BIRTH, "+1990-01-01"));
        assertThrows(IllegalArgumentException.class, () -> protector.protect(ProtectedField.NIDA_NUMBER, " "));
        assertThrows(NullPointerException.class, () -> protector.protect(ProtectedField.NIDA_NUMBER, null));
        IllegalArgumentException forged = assertThrows(IllegalArgumentException.class, () -> protector.reveal(
                ProtectedField.NIDA_NUMBER, new ProtectedValue("plaintext-not-ciphertext", "h", "v1")));
        assertFalse(forged.getMessage().contains("plaintext-not-ciphertext"), forged.getMessage());
    }

    @Test
    void FR_SHR_090_keyRotationReEncryptsWithoutDowntime() {
        List<UUID> before = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            String nida = "19700101-00000-00000-0" + i;
            before.add(TenantContext.callAs(MFI_B, () -> saveMember("Rotate " + nida, nida, "+25570000010" + nida.charAt(22),
                    "1970-01-01")));
        }
        String oldVersion = TenantContext.callAs(MFI_B, () -> load(before.getFirst(), "nida")).keyVersion();

        VaultTestSupport.rotateEncryptionKey();
        String newVersion = protector.currentKeyVersion();
        assertNotEquals(oldVersion, newVersion);

        // Between rotation and re-encryption: old rows still read and search, new rows use the new key.
        assertEquals(List.of(before.get(2)), TenantContext.callAs(MFI_B, () -> findByNida("19700101-00000-00000-02")));
        assertEquals("19700101000000000002", protector.reveal(ProtectedField.NIDA_NUMBER,
                TenantContext.callAs(MFI_B, () -> load(before.get(2), "nida"))));
        UUID fresh = TenantContext.callAs(MFI_B, () -> saveMember("After rotation", "19700101-00000-00000-09",
                "+255700000199", "1970-01-01"));
        assertEquals(newVersion, TenantContext.callAs(MFI_B, () -> load(fresh, "nida")).keyVersion());

        // Re-encrypt in small batches while the table stays readable.
        ProtectedFieldRewrapper rewrapper = new ProtectedFieldRewrapper(service, protector);
        int rewrapped = TenantContext.callAs(MFI_B, () ->
                rewrapper.rewrap("member", "id", "nida", ProtectedField.NIDA_NUMBER, 2));
        assertTrue(rewrapped >= before.size(), "rewrapped " + rewrapped);
        for (UUID id : before) {
            ProtectedValue v = TenantContext.callAs(MFI_B, () -> load(id, "nida"));
            assertEquals(newVersion, v.keyVersion());
            assertTrue(v.ciphertext().startsWith("vault:" + newVersion + ":"), "rewrapped ciphertext");
        }
        assertEquals("19700101000000000002", protector.reveal(ProtectedField.NIDA_NUMBER,
                TenantContext.callAs(MFI_B, () -> load(before.get(2), "nida"))));
        assertEquals(List.of(before.get(2)), TenantContext.callAs(MFI_B, () -> findByNida("19700101-00000-00000-02")));
        // Idempotent: nothing left on the old key.
        assertEquals(0, TenantContext.callAs(MFI_B, () ->
                rewrapper.rewrap("member", "id", "nida", ProtectedField.NIDA_NUMBER, 2)));
    }

    // --- a minimal service repository over the protected columns ---

    private static UUID saveMember(String name, String nida, String phone, String dob) {
        UUID id = UUID.randomUUID();
        ProtectedValue n = protector.protect(ProtectedField.NIDA_NUMBER, nida);
        ProtectedValue p = protector.protect(ProtectedField.PHONE, phone);
        ProtectedValue d = protector.protect(ProtectedField.DATE_OF_BIRTH, dob);
        try (Connection c = service.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO member (id, mfi_id, name,"
                     + " nida_ciphertext, nida_hash, nida_key_version, phone_ciphertext, phone_hash, phone_key_version,"
                     + " date_of_birth_ciphertext, date_of_birth_hash, date_of_birth_key_version)"
                     + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setObject(1, id);
            ps.setObject(2, TenantContext.require());
            ps.setString(3, name);
            int i = 4;
            for (ProtectedValue v : List.of(n, p, d)) {
                ps.setString(i++, v.ciphertext());
                ps.setString(i++, v.keyedHash());
                ps.setString(i++, v.keyVersion());
            }
            ps.executeUpdate();
            return id;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<UUID> findByNida(String nida) {
        String hash = protector.searchHash(ProtectedField.NIDA_NUMBER, nida);
        try (Connection c = service.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id FROM member WHERE nida_hash = ? ORDER BY id")) {
            ps.setString(1, hash);
            List<UUID> ids = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getObject(1, UUID.class));
                }
            }
            return ids;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ProtectedValue load(UUID id, String column) {
        try (Connection c = service.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT " + column + "_ciphertext, " + column + "_hash, "
                     + column + "_key_version FROM member WHERE id = ?")) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "row " + id);
                return new ProtectedValue(rs.getString(1), rs.getString(2), rs.getString(3));
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String adminRead(String column, UUID id) throws SQLException {
        try (Connection c = pg.adminDataSource().getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT " + column + " FROM " + SCHEMA + ".member WHERE id = ?")) {
            ps.setObject(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getString(1);
            }
        }
    }
}
