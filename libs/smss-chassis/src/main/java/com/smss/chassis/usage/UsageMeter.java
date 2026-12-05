package com.smss.chassis.usage;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;

/**
 * Counts usage per MFI (from the tenant context) and meter; once a day on the chassis clock the
 * library publishes one platform.UsageReported per MFI and meter through the outbox (D-23).
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#12")
public interface UsageMeter {

    /** Adds {@code quantity} to {@code meter} (for example "sms.sent") for the current MFI. */
    void count(String meter, long quantity);

    /** Same, for a provider-call meter that carries its tariff profile. */
    void count(String meter, long quantity, String tariffProfile);

    /** Placeholder until smss-chassis#12 ships: every call throws NotYetImplementedException. */
    static UsageMeter unimplemented() {
        return Unimplemented.of(UsageMeter.class, "usage reporting", "smss-chassis#12");
    }
}
