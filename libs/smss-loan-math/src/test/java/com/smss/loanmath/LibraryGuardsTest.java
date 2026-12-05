package com.smss.loanmath;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * smss-loan-math#01 AC 3 and AC 4 as build guards over every class of the library: no binary
 * floating point anywhere; no numeric constant that could hide a regulatory or [Default] value;
 * every calculation result echoes the rule values it used.
 */
class LibraryGuardsTest {

    private static final Path SOURCES = Path.of(System.getProperty("smss.loanmath.mainSources"));
    private static final Set<Class<?>> FLOATING = Set.of(double.class, float.class, Double.class, Float.class,
            double[].class, float[].class);
    private static final Set<Class<?>> NUMERIC = Set.of(int.class, long.class, short.class, byte.class, Integer.class,
            Long.class, BigDecimal.class, BigInteger.class, Amount.class, AnnualRate.class, RuleValue.class);

    /**
     * Numeric constants that are representation conventions of §15 (storage precision), not rule
     * values. Anything else needs a rule-engine parameter instead. Add here only with a reason.
     */
    private static final Set<String> ALLOWED_CONSTANTS = Set.of(
            "com.smss.loanmath.money.Amount.SCALE", "com.smss.loanmath.money.Amount.PRECISION",
            "com.smss.loanmath.money.AnnualRate.SCALE", "com.smss.loanmath.money.AnnualRate.PRECISION",
            // smss-loan-math#07: numerical solver settings of the EAR root finder (convergence
            // tolerance and iteration cap), documented in the API; not regulatory values.
            "com.smss.loanmath.ear.EffectiveAnnualRate.TOLERANCE",
            "com.smss.loanmath.ear.EffectiveAnnualRate.MAX_ITERATIONS",
            // 0.11.0 review fixes: the actual/365 day count of the §15.1/§15.2 formulas (R ÷ 365), and
            // the SRS §15.4 bound on τ ("up to TZS 1,000"), which only validates the caller's τ.
            "com.smss.loanmath.money.AnnualRate.DAYS_PER_YEAR",
            "com.smss.loanmath.dpd.DaysPastDue.MAX_UNPAID_TOLERANCE");

    @Test
    void LM01_noBinaryFloatingPointInAnySignatureFieldOrLocalSource() throws IOException {
        List<String> found = new ArrayList<>();
        for (Class<?> c : PublicApi.allTypes()) {
            for (Field f : c.getDeclaredFields()) {
                if (FLOATING.contains(f.getType())) {
                    found.add(c.getName() + "." + f.getName());
                }
            }
            for (Method m : c.getDeclaredMethods()) {
                if (FLOATING.contains(m.getReturnType()) || Stream.of(m.getParameterTypes()).anyMatch(FLOATING::contains)) {
                    found.add(c.getName() + "." + m.getName() + "()");
                }
            }
            for (Constructor<?> k : c.getDeclaredConstructors()) {
                if (Stream.of(k.getParameterTypes()).anyMatch(FLOATING::contains)) {
                    found.add(c.getName() + " constructor");
                }
            }
        }
        // Locals and casts are not visible to reflection: check the sources as well.
        Pattern keyword = Pattern.compile("\\b(double|float|Double|Float)\\b|\\bMath\\.");
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                if (keyword.matcher(Files.readString(f)).find()) {
                    found.add(SOURCES.relativize(f).toString());
                }
            }
        }
        assertEquals(List.of(), found, "binary floating point is not allowed (§15, D-32)");
    }

    @Test
    void LM01_noNumericConstantCanHideARegulatoryOrDefaultValue() {
        List<String> found = new ArrayList<>();
        for (Class<?> c : PublicApi.allTypes()) {
            for (Field f : c.getDeclaredFields()) {
                int m = f.getModifiers();
                String name = c.getName() + "." + f.getName();
                if (Modifier.isStatic(m) && NUMERIC.contains(f.getType()) && !f.getName().equals("serialVersionUID")
                        && !ALLOWED_CONSTANTS.contains(name)) {
                    found.add(name);
                }
            }
        }
        assertEquals(List.of(), found, "regulatory and [Default] values must be RuleValue inputs, never constants");
    }

    @Test
    void LM01_everyCalculationResultEchoesTheRuleValuesItUsed() {
        List<Class<?>> results = new ArrayList<>();
        for (Class<?> c : PublicApi.allTypes()) {
            for (Method m : c.getDeclaredMethods()) {
                if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())
                        && c.getAnnotation(Api.class) != null && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].getSimpleName().endsWith("Request")) {
                    results.add(m.getReturnType());
                }
            }
        }
        assertEquals(13, results.size(), "entry-point methods found: " + results);
        for (Class<?> r : results) {
            assertTrue(r.isRecord(), r + " is a record");
            RecordComponent echo = Stream.of(r.getRecordComponents())
                    .filter(rc -> rc.getName().equals("parametersUsed")).findFirst()
                    .orElseThrow(() -> new AssertionError(r + " has no parametersUsed()"));
            assertTrue(isListOfRuleValues(echo.getGenericType()), r + ".parametersUsed is List<RuleValue<?>>");
        }
    }

    private static boolean isListOfRuleValues(Type t) {
        if (t instanceof ParameterizedType list && list.getRawType() == List.class
                && list.getActualTypeArguments()[0] instanceof ParameterizedType rv) {
            return rv.getRawType() == RuleValue.class && rv.getActualTypeArguments()[0] instanceof WildcardType;
        }
        return false;
    }
}
