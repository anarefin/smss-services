package com.smss.chassis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** smss-chassis#01 AC 4: JSON Schemas for the §18.3 envelope (D-30), exception events (D-04), usage (D-23). */
class EventSchemasTest {

    private static final String ENVELOPE = "events/EventEnvelope.json";
    private static final String RAISED = "events/ExceptionRaised.json";
    private static final String RESOLVED = "events/ExceptionResolved.json";
    private static final String USAGE = "events/UsageReported.json";

    /** The §18.3 example, field for field (SHARED-CORE.md §18.3). */
    private static String envelope(String eventType, String payload) {
        return """
                {
                  "event_id": "0193f1c2-7a1b-7c3d-8e4f-123456789abc",
                  "event_type": "%s",
                  "event_version": 1,
                  "mfi_id": "0192ab00-0000-7000-8000-000000000001",
                  "source": "loan-servicing",
                  "aggregate_id": "0193f1c2-0000-7000-8000-00000000aaaa",
                  "aggregate_seq": 42,
                  "occurred_at": "2026-12-04T07:15:00Z",
                  "value_date": "2026-12-03",
                  "correlation_id": "ptx-123",
                  "payload": %s
                }
                """.formatted(eventType, payload);
    }

    @Test
    void CH01_envelopeSchemaKeepsTheSrsFieldNamesUnchanged() {
        JsonNode schema = Contracts.read(ENVELOPE);
        Set<String> expected = new TreeSet<>(List.of(
                "event_id", "event_type", "event_version", "mfi_id", "source", "aggregate_id",
                "aggregate_seq", "occurred_at", "value_date", "correlation_id", "payload"));
        Set<String> properties = new TreeSet<>(schema.get("properties").propertyNames());
        Set<String> required = new TreeSet<>();
        schema.get("required").forEach(n -> required.add(n.asString()));
        assertEquals(expected, properties, "envelope properties");
        assertEquals(expected, required, "every envelope field is present on the wire");
        assertEquals("https://json-schema.org/draft/2020-12/schema", schema.get("$schema").asString());
    }

    @Test
    void CH01_srsEnvelopeExampleIsValid() {
        assertEquals(List.of(), Contracts.validate(ENVELOPE, envelope("loan.RepaymentAllocated", "{}")));
    }

    @Test
    void CH01_envelopeRejectsMissingOrRenamedFields() {
        String renamed = envelope("loan.RepaymentAllocated", "{}").replace("\"aggregate_seq\"", "\"aggregateSeq\"");
        assertFalse(Contracts.validate(ENVELOPE, renamed).isEmpty(), "camelCase aggregateSeq must be refused");
        String badType = envelope("RepaymentAllocated", "{}");
        assertFalse(Contracts.validate(ENVELOPE, badType).isEmpty(), "event_type needs <domain>.<Event>");
        String badMfi = envelope("loan.RepaymentAllocated", "{}").replace("0192ab00-0000-7000-8000-000000000001", "mfi-1");
        assertFalse(Contracts.validate(ENVELOPE, badMfi).isEmpty(), "mfi_id must be a UUID");
    }

    @Test
    void CH01_envelopeAllowsNullValueDateAndCorrelationId() {
        String json = envelope("loan.RepaymentAllocated", "{}")
                .replace("\"2026-12-03\"", "null").replace("\"ptx-123\"", "null");
        assertEquals(List.of(), Contracts.validate(ENVELOPE, json));
    }

    @Test
    void CH01_exceptionRaisedCarriesTheD04Fields() {
        String payload = """
                {
                  "exception_id": "0193f1c2-0000-7000-8000-00000000bbbb",
                  "type": "PAYMENT_UNMATCHED",
                  "severity": "financial",
                  "source_service": "payment-tracker",
                  "source_record": { "type": "payment", "id": "0193f1c2-0000-7000-8000-00000000cccc" },
                  "branch_id": null,
                  "owner_role": "finance-officer",
                  "sla": "PT24H",
                  "detail": "No loan matched the reference"
                }
                """;
        assertEquals(List.of(), Contracts.validate(RAISED, envelope("exception.Raised", payload)));

        String badSeverity = payload.replace("\"financial\"", "\"urgent\"");
        assertFalse(Contracts.validate(RAISED, envelope("exception.Raised", badSeverity)).isEmpty(),
                "severity is critical | financial | operational (FR-SHR-080)");
        String noOwner = payload.replace("\"owner_role\": \"finance-officer\",", "");
        assertFalse(Contracts.validate(RAISED, envelope("exception.Raised", noOwner)).isEmpty(), "owner_role required");
        assertFalse(Contracts.validate(RAISED, envelope("exception.Resolved", payload)).isEmpty(),
                "exception.Raised schema pins event_type");
    }

    @Test
    void CH01_exceptionResolvedReferencesTheRaisedException() {
        String payload = """
                {
                  "exception_id": "0193f1c2-0000-7000-8000-00000000bbbb",
                  "type": "PAYMENT_UNMATCHED",
                  "source_service": "payment-tracker",
                  "source_record": { "type": "payment", "id": "0193f1c2-0000-7000-8000-00000000cccc" },
                  "resolution": "Matched manually to loan L-1",
                  "resolved_by": "0193f1c2-0000-7000-8000-00000000dddd"
                }
                """;
        assertEquals(List.of(), Contracts.validate(RESOLVED, envelope("exception.Resolved", payload)));
        String noId = payload.replace("\"exception_id\": \"0193f1c2-0000-7000-8000-00000000bbbb\",", "");
        assertFalse(Contracts.validate(RESOLVED, envelope("exception.Resolved", noId)).isEmpty(), "exception_id required");
    }

    @Test
    void CH01_usageReportedCarriesTheD23Fields() {
        String payload = """
                { "meter": "sms.sent", "quantity": 1250, "date": "2026-12-03", "tariff_profile": "SMS-STANDARD" }
                """;
        assertEquals(List.of(), Contracts.validate(USAGE, envelope("platform.UsageReported", payload)));
        String noTariff = """
                { "meter": "loans.active", "quantity": 0, "date": "2026-12-03", "tariff_profile": null }
                """;
        assertEquals(List.of(), Contracts.validate(USAGE, envelope("platform.UsageReported", noTariff)));

        List<String> invalid = new ArrayList<>();
        for (String bad : List.of(
                payload.replace("1250", "-1"),
                payload.replace("1250", "12.5"),
                payload.replace("\"meter\": \"sms.sent\",", ""))) {
            if (Contracts.validate(USAGE, envelope("platform.UsageReported", bad)).isEmpty()) {
                invalid.add(bad);
            }
        }
        assertTrue(invalid.isEmpty(), "accepted invalid usage payloads: " + invalid);
    }
}
