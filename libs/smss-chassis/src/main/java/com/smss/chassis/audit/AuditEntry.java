package com.smss.chassis.audit;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Map;
import java.util.Objects;

/**
 * One audit record (D-03). Actor, mfi_id and timestamp are added by the writer from the security
 * context, tenant context and chassis clock. The final field list follows audit's published record
 * schema (audit#01), so members may still be added.
 *
 * @param before     changed fields before the change (empty for a create, view or export)
 * @param after      changed fields after the change (empty for a delete, view or export)
 * @param ipOrDevice caller IP address or DFA device id, or {@code null}
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#09")
public record AuditEntry(
        String action,
        String entityType,
        String entityId,
        Map<String, Object> before,
        Map<String, Object> after,
        String ipOrDevice) {

    public AuditEntry {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(entityType, "entityType");
        Objects.requireNonNull(entityId, "entityId");
        before = before == null ? Map.of() : Map.copyOf(before);
        after = after == null ? Map.of() : Map.copyOf(after);
    }
}
