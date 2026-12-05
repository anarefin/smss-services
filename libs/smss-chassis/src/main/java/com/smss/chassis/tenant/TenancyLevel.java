package com.smss.chassis.tenant;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;

/** The three tenancy levels of SHARED-CORE §5.2; the same service code serves all of them (FR-PLT-010). */
@Api(stability = Stability.STABLE, since = "0.2.0")
public enum TenancyLevel {

    /** Level 1: shared tables in the service's schema, isolated by mfi_id and RLS. */
    POOLED(1),

    /** Level 2: the MFI's own schema for this service on a shared database, RLS kept on. */
    DEDICATED_SCHEMA(2),

    /** Level 3: the MFI's own database, one schema per service, RLS kept on. */
    DEDICATED_DATABASE(3);

    private final int number;

    TenancyLevel(int number) {
        this.number = number;
    }

    /** The level number used in the SRS (1, 2 or 3). */
    public int number() {
        return number;
    }
}
