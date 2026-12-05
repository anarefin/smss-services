package com.smss.chassis.dataprotection;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** Fields encrypted at field level with a keyed hash for exact-match search (FR-SHR-090). */
@Api(stability = Stability.STABLE, since = "0.1.0")
public enum ProtectedField {
    NIDA_NUMBER,
    PHONE,
    DATE_OF_BIRTH
}
