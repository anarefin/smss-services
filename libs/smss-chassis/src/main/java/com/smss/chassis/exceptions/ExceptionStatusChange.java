package com.smss.chassis.exceptions;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * An exceptions.StatusChanged for an exception this service raised, joined with what the service
 * recorded when it raised it ({@link ExceptionStatusHandler}).
 *
 * @param status    the status exceptions-recon reports
 * @param changedAt the event's occurred_at
 * @param payload   the whole event payload, for fields beyond exception_id and status
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#10")
public record ExceptionStatusChange(
        UUID exceptionId,
        String status,
        String type,
        String sourceRecordType,
        String sourceRecordId,
        Instant changedAt,
        JsonNode payload) {
}
