package com.smss.chassis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.clock.SmssClock;
import com.smss.chassis.event.EventEnvelope;
import com.smss.chassis.exceptions.ExceptionSeverity;
import com.smss.chassis.money.Money;
import com.smss.chassis.problem.Problem;
import com.smss.chassis.problem.ProblemCodes;
import com.smss.chassis.tenant.MissingTenantException;
import com.smss.chassis.tenant.TenantContext;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** smss-chassis#01 AC 2: the parts marked STABLE / INCUBATING in 0.1.0 really work. */
class ImplementedCoreTypesTest {

    private static final UUID MFI_A = UUID.fromString("0192ab00-0000-7000-8000-00000000000a");
    private static final UUID MFI_B = UUID.fromString("0192ab00-0000-7000-8000-00000000000b");

    @Test
    void CH01_versionIsReadFromTheArtifact() {
        assertEquals(System.getProperty("smss.chassis.version"), ChassisInfo.version());
    }

    @Test
    void CH01_tenantContextIsEmptyByDefaultAndRestoresAfterNesting() {
        assertTrue(TenantContext.current().isEmpty());
        assertThrows(MissingTenantException.class, TenantContext::require);
        TenantContext.runAs(MFI_A, () -> {
            assertEquals(MFI_A, TenantContext.require());
            assertEquals(MFI_B, TenantContext.callAs(MFI_B, TenantContext::require));
            assertEquals(MFI_A, TenantContext.require());
        });
        assertTrue(TenantContext.current().isEmpty());
    }

    @Test
    void CH01_tenantContextIsRestoredWhenWorkThrows() {
        assertThrows(IllegalStateException.class, () -> TenantContext.runAs(MFI_A, () -> {
            throw new IllegalStateException("boom");
        }));
        assertTrue(TenantContext.current().isEmpty());
    }

    @Test
    void CH01_moneyHasNoDoubleOrFloatEntryPoint() {
        for (Method m : Money.class.getMethods()) {
            assertFalse(Arrays.stream(m.getParameterTypes()).anyMatch(t -> t == double.class || t == float.class
                    || t == Double.class || t == Float.class), m.toString());
        }
        for (Constructor<?> c : Money.class.getConstructors()) {
            throw new AssertionError("Money must have no public constructor: " + c);
        }
    }

    @Test
    void CH01_moneyKeepsTwoDecimalsAndNeedsExplicitRounding() {
        assertEquals("184600.00", Money.parse("184600").toString());
        assertEquals("184600.00", Money.of(new BigDecimal("184600.0")).toString());
        assertThrows(ArithmeticException.class, () -> Money.parse("10.005"));
        assertEquals("10.01", Money.of(new BigDecimal("10.005"), RoundingMode.HALF_UP).toString());
        assertEquals("0.00", Money.zero().toString());
        Money a = Money.parse("100.10");
        assertEquals(Money.parse("150.35"), a.plus(Money.parse("50.25")));
        assertEquals(Money.parse("-0.15"), a.minus(Money.parse("100.25")));
        assertEquals("33.37", a.multiply(new BigDecimal("0.333333"), RoundingMode.HALF_UP).toString());
        assertEquals("33.36", a.multiply(new BigDecimal("0.333333"), RoundingMode.DOWN).toString());
        assertTrue(a.negate().isNegative() && a.isPositive() && Money.zero().isZero());
        assertTrue(Money.parse("1.00").compareTo(Money.parse("2.00")) < 0);
        assertEquals(Money.parse("1").hashCode(), Money.parse("1.00").hashCode());
        assertEquals("TZS", Money.CURRENCY);
    }

    @Test
    void CH01_clockReadsBusinessDateInEastAfricaTime() {
        SmssClock clock = SmssClock.fixed(Instant.parse("2026-12-03T22:30:00Z"), SmssClock.EAT);
        assertEquals(LocalDate.parse("2026-12-04"), clock.today(), "22:30 UTC is 01:30 EAT the next day");
        assertEquals(Instant.parse("2026-12-03T22:30:00Z"), clock.asJavaClock().instant());
        assertEquals(SmssClock.EAT, clock.asJavaClock().getZone());
        assertEquals(ZoneOffset.UTC, clock.asJavaClock().withZone(ZoneOffset.UTC).getZone());
        assertEquals(SmssClock.EAT, SmssClock.system().zone());
        assertFalse(SmssClock.system().now().isBefore(Instant.parse("2026-01-01T00:00:00Z")));
    }

    @Test
    void CH01_envelopeRecordMapsOneToOneOntoTheSchemaFields() {
        List<String> components = Arrays.stream(EventEnvelope.class.getRecordComponents())
                .map(RecordComponent::getName).map(ImplementedCoreTypesTest::snake).toList();
        assertEquals(EventEnvelope.WIRE_FIELDS, components);

        EventEnvelope e = new EventEnvelope(UUID.fromString("0193f1c2-7a1b-7c3d-8e4f-123456789abc"),
                "exception.Raised", 1, MFI_A, "payment-tracker", "pay-1", 0,
                Instant.parse("2026-12-04T07:15:00Z"), null, null,
                Map.of("exception_id", "0193f1c2-0000-7000-8000-00000000bbbb", "type", "PAYMENT_UNMATCHED",
                        "severity", ExceptionSeverity.FINANCIAL.wireValue(), "source_service", "payment-tracker",
                        "source_record", Map.of("type", "payment", "id", "pay-1"),
                        "owner_role", "finance-officer", "sla", "PT24H"));
        String json = Contracts.JSON.writeValueAsString(e.toWireMap());
        assertEquals(List.of(), Contracts.validate("events/ExceptionRaised.json", json), json);
    }

    @Test
    void CH01_envelopeRefusesValuesTheSchemaRefuses() {
        assertThrows(IllegalArgumentException.class, () -> envelope("RepaymentAllocated", 1, 0));
        assertThrows(IllegalArgumentException.class, () -> envelope("loan.RepaymentAllocated", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> envelope("loan.RepaymentAllocated", 1, -1));
        assertThrows(NullPointerException.class, () -> new EventEnvelope(UUID.randomUUID(), "loan.X", 1, null,
                "loan-servicing", "a", 0, Instant.EPOCH, null, null, Map.of()));
    }

    @Test
    void CH01_problemCarriesStableCodeAndRuleKeyTogetherWithVersion() {
        Problem p = new Problem(null, "Blocked", 422, "Imezuiwa", null, ProblemCodes.RULE_BLOCKED, "LND-001", 3);
        assertEquals("LND-001", p.ruleKey());
        assertThrows(IllegalArgumentException.class,
                () -> new Problem(null, "x", 422, "x", null, ProblemCodes.RULE_BLOCKED, "LND-001", null));
        assertThrows(IllegalArgumentException.class,
                () -> new Problem(null, "x", 200, "x", null, ProblemCodes.RULE_BLOCKED, null, null));
    }

    private static EventEnvelope envelope(String type, int version, long seq) {
        return new EventEnvelope(UUID.randomUUID(), type, version, MFI_A, "loan-servicing", "loan-1", seq,
                Instant.EPOCH, LocalDate.EPOCH, "ptx", Map.of());
    }

    private static String snake(String camel) {
        return camel.replaceAll("([A-Z])", "_$1").toLowerCase(java.util.Locale.ROOT);
    }
}
