package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;

/**
 * What a service stores for a {@link ProtectedField}: ciphertext, the keyed hash used for search,
 * and the key version that encrypted it (keys come from Vault).
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record ProtectedValue(String ciphertext, String keyedHash, String keyVersion) {

    public ProtectedValue {
        Objects.requireNonNull(ciphertext, "ciphertext");
        Objects.requireNonNull(keyedHash, "keyedHash");
        Objects.requireNonNull(keyVersion, "keyVersion");
    }

    /** Never prints the ciphertext or hash. */
    @Override
    public String toString() {
        return "ProtectedValue[keyVersion=" + keyVersion + "]";
    }
}
