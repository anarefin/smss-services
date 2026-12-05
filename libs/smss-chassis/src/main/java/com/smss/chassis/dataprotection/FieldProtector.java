package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;
import com.smss.chassis.internal.VaultFieldProtector;
import com.smss.chassis.internal.VaultTokenFile;
import java.net.URI;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Field-level encryption and keyed-hash search for NIDA number, phone and date of birth (FR-SHR-090).
 * A service calls {@link #protect} before the value reaches the database and stores the returned
 * {@link ProtectedValue} in the three columns of {@link ProtectedColumns}; it searches by exact value
 * with {@code WHERE <column>_hash = searchHash(field, value)}, which RLS keeps to the caller's MFI.
 *
 * <p>Values are normalised before encryption and hashing, so differently written forms of the same
 * value match: NIDA number without spaces and hyphens, upper case; phone without spaces, hyphens,
 * dots and parentheses (optional leading {@code +}, 4-15 digits); date of birth strict ISO
 * {@code yyyy-MM-dd}. {@link #reveal} returns the normalised form. Input longer than
 * {@link #MAX_INPUT_LENGTH} or not of the field's form is refused with
 * {@link IllegalArgumentException}; messages never contain the value.
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#13")
public interface FieldProtector {

    /** Longest raw input accepted for any protected field, checked before anything else. */
    int MAX_INPUT_LENGTH = 64;

    /** Encrypts {@code plaintext} and computes its keyed hash. */
    ProtectedValue protect(ProtectedField field, String plaintext);

    /** Decrypts a stored value (any key version still enabled in Vault). */
    String reveal(ProtectedField field, ProtectedValue value);

    /** Keyed hash of {@code plaintext}, to search the stored hash column by exact value. */
    String searchHash(ProtectedField field, String plaintext);

    /**
     * Re-encrypts a stored value with the latest key version without exposing the plaintext; the
     * keyed hash is unchanged. Used after a key rotation ({@link ProtectedFieldRewrapper}).
     */
    ProtectedValue rewrap(ProtectedField field, ProtectedValue value);

    /** Key version that {@link #protect} uses now (for example {@code v2}). */
    String currentKeyVersion();

    /**
     * Keys from Vault transit (platform-compose#02): reads the key names from the KV secret
     * {@code secret/smss/shared/field-encryption} and encrypts with its {@code encryption-key}
     * (aes256-gcm96) and hashes with its {@code search-hash-key} (HMAC-SHA-256). Key material never
     * leaves Vault. Fails fast ({@link IllegalStateException}) when Vault or the secret is not reachable.
     *
     * @param vaultAddress for example {@code http://vault:8200} ({@code VAULT_ADDR})
     * @param token        a Vault token with the service's {@code smss-<service>} policy ({@code VAULT_TOKEN})
     */
    static FieldProtector vault(URI vaultAddress, String token) {
        Objects.requireNonNull(token, "token");
        return vault(vaultAddress, () -> token);
    }

    /**
     * As {@link #vault(URI, String)}, the token read from {@code tokenFile} ({@code VAULT_TOKEN_FILE},
     * for example {@code /run/smss-vault/token}, which holds the service's scoped token; CHANGE-REQUESTS
     * #11). The file is re-read when its modification time or size changes, and once more after a 403
     * from Vault before the call is retried. The service's production wiring; the String overload is for
     * tests. Since 0.3.0.
     */
    static FieldProtector vault(URI vaultAddress, Path tokenFile) {
        return vault(vaultAddress, new VaultTokenFile(tokenFile));
    }

    /** As {@link #vault(URI, String)}, the token read on every call (for renewed tokens). */
    static FieldProtector vault(URI vaultAddress, Supplier<String> token) {
        return VaultFieldProtector.connect(vaultAddress, token);
    }

    /** Placeholder until smss-chassis#13 ships: every call throws NotYetImplementedException. */
    static FieldProtector unimplemented() {
        return Unimplemented.of(FieldProtector.class, "field encryption", "smss-chassis#13");
    }
}
