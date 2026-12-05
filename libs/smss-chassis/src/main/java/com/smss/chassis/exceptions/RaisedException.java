package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

/**
 * An exception to raise (D-04), matching the exception.Raised payload. The SLA comes from the
 * service's configuration or the rule engine, never a hard-coded value.
 *
 * @param type             stable upper-case type code, for example PAYMENT_UNMATCHED
 * @param sourceRecordType type of the record the exception is about, for example "payment"
 * @param branchId         branch of the source record, or {@code null}
 * @param detail           free text, or {@code null}
 */
@Api(stability = Stability.STABLE, since = "0.1.0")
public record RaisedException(
        String type,
        ExceptionSeverity severity,
        String sourceRecordType,
        String sourceRecordId,
        UUID branchId,
        String ownerRole,
        Duration sla,
        String detail) {

    public RaisedException {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(sourceRecordType, "sourceRecordType");
        Objects.requireNonNull(sourceRecordId, "sourceRecordId");
        Objects.requireNonNull(ownerRole, "ownerRole");
        Objects.requireNonNull(sla, "sla");
        if (!type.matches("^[A-Z][A-Z0-9_]*$")) {
            throw new IllegalArgumentException("type must be an upper-case code: " + type);
        }
        if (sla.isNegative() || sla.isZero()) {
            throw new IllegalArgumentException("sla must be positive: " + sla);
        }
    }
}
