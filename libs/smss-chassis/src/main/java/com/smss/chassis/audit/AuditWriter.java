package com.smss.chassis.audit;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;

/**
 * Writes an audit record to the service's {@code audit_outbox} table in the caller's transaction
 * (D-03); cdc-relay delivers it to audit {@code POST /audit-records}.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#09")
public interface AuditWriter {

    void record(AuditEntry entry);

    /** Placeholder until smss-chassis#09 ships: every call throws NotYetImplementedException. */
    static AuditWriter unimplemented() {
        return Unimplemented.of(AuditWriter.class, "audit outbox", "smss-chassis#09");
    }
}
