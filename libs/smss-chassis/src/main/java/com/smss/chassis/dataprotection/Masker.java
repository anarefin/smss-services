package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;

/**
 * Role-based masking of personal data in responses (FR-SHR-091): field officers see full phone only
 * for their own portfolio; sector analysts never see personal data.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#14")
public interface Masker {

    /** {@code value} as {@code viewer} may see it: unchanged or masked. */
    String apply(PersonalDataKind kind, String value, Viewer viewer);

    /** Placeholder until smss-chassis#14 ships: every call throws NotYetImplementedException. */
    static Masker unimplemented() {
        return Unimplemented.of(Masker.class, "masking", "smss-chassis#14");
    }
}
