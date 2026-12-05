package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** What a role may see of one kind of personal data (FR-SHR-091), as set in the {@link MaskingPolicy}. */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#14")
public enum MaskingAccess {

    /** Masked completely: {@link Masker#REDACTED}, nothing of the value shows. */
    REDACTED,

    /** Masked, keeping only the policy's visible suffix of the kind (for example the last 3 phone digits). */
    MASKED,

    /** In full for records in the viewer's own portfolio, otherwise {@link #MASKED}. */
    OWN_PORTFOLIO,

    /** In full. */
    FULL
}
