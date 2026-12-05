package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** Kinds of personal data a response field can carry, for role-based masking (FR-SHR-091). */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#14")
public enum PersonalDataKind {
    NAME,
    PHONE,
    NIDA_NUMBER,
    DATE_OF_BIRTH,
    ADDRESS,
    OTHER
}
