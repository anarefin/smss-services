package com.smss.chassis.money;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.chassis.json.SmssJsonModule;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.json.JsonMapper;

/** smss-chassis#07: Money value type (BigDecimal, scale 2, TZS, NUMERIC(18,2)). */
class MoneyTest {

    private static final Set<Class<?>> BINARY_FLOATING = Set.of(double.class, float.class, Double.class, Float.class);
    private static final String MAX = "9999999999999999.99";

    // AC 1: construction from double or float is impossible.
    @Test
    void CH07_constructionFromDoubleOrFloatIsImpossible() {
        List<String> offenders = new ArrayList<>();
        for (Constructor<?> c : Money.class.getDeclaredConstructors()) {
            if (!Modifier.isPrivate(c.getModifiers())) {
                offenders.add("non-private constructor " + c);
            }
        }
        for (Method m : Money.class.getMethods()) {
            if (Arrays.stream(m.getParameterTypes()).anyMatch(BINARY_FLOATING::contains)
                    || BINARY_FLOATING.contains(m.getReturnType())) {
                offenders.add(m.toString());
            }
        }
        for (Method m : MoneyConverter.class.getMethods()) {
            if (Arrays.stream(m.getParameterTypes()).anyMatch(BINARY_FLOATING::contains)) {
                offenders.add(m.toString());
            }
        }
        assertEquals(List.of(), offenders);
    }

    // AC 2: arithmetic requires an explicit rounding mode where scale could change.
    @Test
    void CH07_everyScaleChangingOperationTakesARoundingMode() {
        List<String> offenders = new ArrayList<>();
        for (Method m : Money.class.getMethods()) {
            List<Class<?>> params = Arrays.asList(m.getParameterTypes());
            if (params.contains(BigDecimal.class) && !params.contains(RoundingMode.class)
                    && !m.getName().equals("of")) {
                offenders.add(m.toString());
            }
        }
        assertEquals(List.of(), offenders, "BigDecimal operands without a RoundingMode");
    }

    @Test
    void CH07_scaleChangingArithmeticRoundsWithTheGivenMode() {
        Money hundred = Money.parse("100.00");
        assertEquals(Money.parse("33.33"), hundred.divide(new BigDecimal("3"), RoundingMode.HALF_EVEN));
        assertEquals(Money.parse("33.34"), hundred.divide(new BigDecimal("3"), RoundingMode.UP));
        assertEquals(Money.parse("0.13"), Money.parse("0.25").divide(new BigDecimal("2"), RoundingMode.HALF_UP));
        assertEquals(Money.parse("0.12"), Money.parse("0.25").divide(new BigDecimal("2"), RoundingMode.HALF_EVEN));
        assertEquals(Money.parse("2.46"), Money.parse("12.30").multiply(new BigDecimal("0.2"), RoundingMode.UNNECESSARY));
        assertEquals(Money.parse("0.02"), Money.parse("0.10").multiply(new BigDecimal("0.125"), RoundingMode.CEILING));
        assertEquals(Money.parse("0.01"), Money.parse("0.10").multiply(new BigDecimal("0.125"), RoundingMode.HALF_UP));
        assertEquals(Money.parse("0.00"), Money.parse("0.10").multiply(new BigDecimal("0.04"), RoundingMode.HALF_UP));
        assertThrows(ArithmeticException.class,
                () -> Money.parse("0.10").multiply(new BigDecimal("0.125"), RoundingMode.UNNECESSARY));
        assertThrows(ArithmeticException.class, () -> hundred.divide(new BigDecimal("3"), RoundingMode.UNNECESSARY));
        assertThrows(ArithmeticException.class, () -> hundred.divide(BigDecimal.ZERO, RoundingMode.HALF_UP));
        assertThrows(NullPointerException.class, () -> hundred.divide(new BigDecimal("3"), null));
        assertThrows(NullPointerException.class, () -> hundred.divide(null, RoundingMode.HALF_UP));
        assertThrows(NullPointerException.class, () -> hundred.multiply(BigDecimal.ONE, null));
        assertThrows(NullPointerException.class, () -> hundred.multiply(null, RoundingMode.HALF_UP));
        assertThrows(NullPointerException.class, () -> Money.of(BigDecimal.ONE, null));
        assertThrows(NullPointerException.class, () -> Money.of(null, RoundingMode.HALF_UP));
        assertThrows(NullPointerException.class, () -> Money.of(null));
    }

    @Test
    void CH07_scalePreservingArithmeticIsExact() {
        assertEquals(Money.parse("150.35"), Money.parse("100.10").plus(Money.parse("50.25")));
        assertEquals(Money.parse("-0.15"), Money.parse("100.10").minus(Money.parse("100.25")));
        assertEquals(Money.parse("-100.10"), Money.parse("100.10").negate());
        assertThrows(ArithmeticException.class, () -> Money.of(new BigDecimal("1.001")));
        assertEquals(Money.parse("1.00"), Money.of(new BigDecimal("1.000")));
        assertEquals(Money.parse("1.01"), Money.of(new BigDecimal("1.001"), RoundingMode.CEILING));
    }

    // Security review: operands with a huge scale or precision are refused before any scaling.
    @Test
    void CH07_unboundedOperandsAreRefusedBeforeScaling() {
        Money ten = Money.parse("10.00");
        List<BigDecimal> hostile = List.of(new BigDecimal("1E-999999999"), new BigDecimal("1E+999999999"),
                new BigDecimal("-1E-999999999"), new BigDecimal("1E-33"), new BigDecimal("10000000000000000"));
        for (BigDecimal b : hostile) {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                ArithmeticException e = assertThrows(ArithmeticException.class, () -> Money.of(b, RoundingMode.HALF_UP));
                assertTrue(e.getMessage().length() < 200, e.getMessage());
                assertTrue(e.getMessage().contains("precision " + b.precision() + ", scale " + b.scale()), e.getMessage());
                assertThrows(ArithmeticException.class, () -> Money.of(b));
                assertThrows(ArithmeticException.class, () -> ten.multiply(b, RoundingMode.HALF_UP));
                assertThrows(ArithmeticException.class, () -> ten.divide(b, RoundingMode.HALF_UP));
            }, b.precision() + "/" + b.scale());
        }
        // Inside the window: 32 decimals and 16 integer digits are accepted.
        BigDecimal fine = new BigDecimal("0." + "0".repeat(31) + "1");
        assertEquals(Money.parse("0.00"), Money.of(fine, RoundingMode.HALF_UP));
        assertEquals(Money.parse("0.00"), ten.multiply(fine, RoundingMode.HALF_UP));
        assertEquals(Money.parse("0.01"), Money.of(fine, RoundingMode.UP));
        assertEquals(Money.parse("9999999999999999.00"), Money.of(new BigDecimal("9999999999999999")));
        assertEquals(Money.parse("1000000000000000.00"), Money.of(new BigDecimal("1E+15")));
        assertEquals(Money.parse("1.00"), Money.parse("1000000000000000").divide(new BigDecimal("1E+15"), RoundingMode.UNNECESSARY));
    }

    @Test
    void CH07_overflowMessageReportsPrecisionAndScaleNotTheValue() {
        ArithmeticException e = assertThrows(ArithmeticException.class,
                () -> Money.parse(MAX).multiply(new BigDecimal("9999999999999999"), RoundingMode.HALF_UP));
        String product = new BigDecimal(MAX).multiply(new BigDecimal("9999999999999999")).toPlainString();
        assertFalse(e.getMessage().contains(product), e.getMessage());
        assertTrue(e.getMessage().contains("precision 34, scale 2"), e.getMessage());
    }

    // AC 3 (value side): anything that does not fit NUMERIC(18,2) is rejected, never truncated.
    @Test
    void CH07_overflowBeyondNumeric18_2IsRejected() {
        assertEquals(MAX, Money.parse(MAX).toString());
        assertEquals("-" + MAX, Money.parse("-" + MAX).toString());
        assertEquals(MAX, Money.of(new BigDecimal(MAX)).toString());
        assertThrows(ArithmeticException.class, () -> Money.of(new BigDecimal("10000000000000000")));
        assertThrows(ArithmeticException.class, () -> Money.of(new BigDecimal("-10000000000000000.00")));
        assertThrows(ArithmeticException.class, () -> Money.of(new BigDecimal("9999999999999999.995"), RoundingMode.HALF_UP));
        assertThrows(ArithmeticException.class, () -> Money.of(new BigDecimal("1E+16")));
        Money max = Money.parse(MAX);
        assertThrows(ArithmeticException.class, () -> max.plus(Money.parse("0.01")));
        assertThrows(ArithmeticException.class, () -> max.negate().minus(Money.parse("0.01")));
        assertThrows(ArithmeticException.class, () -> max.multiply(new BigDecimal("2"), RoundingMode.HALF_UP));
        assertThrows(ArithmeticException.class, () -> max.divide(new BigDecimal("0.5"), RoundingMode.HALF_UP));
    }

    // Security review: parse accepts only a strict plain decimal, before any BigDecimal is built.
    @Test
    void CH07_parseRejectsExponentNotation() {
        for (String s : List.of("1e999999999", "1E999999999", "1e2", "1.5E+3", "-1e-999999999", "1e")) {
            assertThrows(NumberFormatException.class, () -> Money.parse(s), s);
        }
    }

    @Test
    void CH07_parseRejectsOverLongInput() {
        assertThrows(NumberFormatException.class, () -> Money.parse("1".repeat(10_000)));
        assertThrows(NumberFormatException.class, () -> Money.parse("0." + "0".repeat(10_000)));
        assertThrows(NumberFormatException.class, () -> Money.parse("-" + "9".repeat(17) + ".99"));
        assertThrows(ArithmeticException.class, () -> Money.parse("10000000000000000"));
        assertThrows(ArithmeticException.class, () -> Money.parse("-10000000000000000"));
        assertThrows(NumberFormatException.class, () -> Money.parse("-10000000000000000.00"));
    }

    @Test
    void CH07_parseRejectsTooManyFractionDigits() {
        assertThrows(ArithmeticException.class, () -> Money.parse("10.005"));
        assertThrows(ArithmeticException.class, () -> Money.parse("10.000"));
        assertThrows(ArithmeticException.class, () -> Money.parse("-0.001"));
    }

    @Test
    void CH07_parseRejectsAnythingButAPlainDecimal() {
        for (String s : List.of("", "-", ".5", "5.", "+5", " 5", "5 ", "1,000.00", "abc", "0x10", "NaN", "Infinity",
                "1.2.3", "١٢٣", "--1")) {
            assertThrows(NumberFormatException.class, () -> Money.parse(s), s);
        }
        assertThrows(NullPointerException.class, () -> Money.parse(null));
        assertEquals("184600.00", Money.parse("184600").toString());
        assertEquals("184600.50", Money.parse("184600.5").toString());
        assertEquals("-0.05", Money.parse("-0.05").toString());
        assertEquals("0.00", Money.parse("-0").toString());
    }

    // AC 4: JSON round trip uses strings such as "184600.00".
    record Disbursement(Money principal, Money fee) {
    }

    @Test
    void CH07_jsonRoundTripUsesTwoDecimalStrings() {
        JsonMapper mapper = JsonMapper.builder().addModule(new SmssJsonModule()).build();
        Disbursement d = new Disbursement(Money.parse("184600"), Money.parse("0.5"));
        String json = mapper.writeValueAsString(d);
        assertEquals("{\"principal\":\"184600.00\",\"fee\":\"0.50\"}", json);
        assertEquals(d, mapper.readValue(json, Disbursement.class));
        assertThrows(DatabindException.class, () -> mapper.readValue("{\"principal\":\"1e999999999\"}", Disbursement.class));
        assertThrows(DatabindException.class, () -> mapper.readValue("{\"principal\":\"" + "9".repeat(5000) + "\"}", Disbursement.class));
        assertThrows(DatabindException.class, () -> mapper.readValue("{\"principal\":\"1.234\"}", Disbursement.class));
    }

    @Test
    void CH07_valueSemantics() {
        Money a = Money.parse("1");
        assertEquals(a, Money.parse("1.00"));
        assertEquals(a.hashCode(), Money.of(new BigDecimal("1.0")).hashCode());
        assertEquals(a, a);
        assertNotEquals(a, Money.parse("1.01"));
        assertFalse(a.equals("1.00"));
        assertFalse(a.equals(null));
        assertTrue(a.compareTo(Money.parse("2.00")) < 0);
        assertTrue(Money.parse("2.00").compareTo(a) > 0);
        assertEquals(0, a.compareTo(Money.parse("1.00")));
        assertSame(Money.zero(), Money.zero());
        assertTrue(Money.zero().isZero() && !Money.zero().isPositive() && !Money.zero().isNegative());
        assertTrue(a.isPositive() && !a.isZero() && !a.isNegative());
        assertTrue(a.negate().isNegative() && !a.negate().isPositive());
        assertEquals(new BigDecimal("1.00"), a.amount());
        assertEquals(2, a.amount().scale());
        assertEquals("TZS", Money.CURRENCY);
        assertEquals(2, Money.SCALE);
        assertEquals(18, Money.PRECISION);
    }
}
