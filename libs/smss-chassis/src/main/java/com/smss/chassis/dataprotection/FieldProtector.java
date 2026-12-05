package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;

/** Field-level encryption and keyed-hash search for NIDA number, phone and date of birth (FR-SHR-090). */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#13")
public interface FieldProtector {

    /** Encrypts {@code plaintext} and computes its keyed hash. */
    ProtectedValue protect(ProtectedField field, String plaintext);

    /** Decrypts a stored value. */
    String reveal(ProtectedField field, ProtectedValue value);

    /** Keyed hash of {@code plaintext}, to search the stored hash column by exact value. */
    String searchHash(ProtectedField field, String plaintext);

    /** Placeholder until smss-chassis#13 ships: every call throws NotYetImplementedException. */
    static FieldProtector unimplemented() {
        return Unimplemented.of(FieldProtector.class, "field encryption", "smss-chassis#13");
    }
}
