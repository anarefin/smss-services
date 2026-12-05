package com.smss.loanmath.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.loanmath.Api;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.ear.CashFlow;
import com.smss.loanmath.ear.EarRequest;
import com.smss.loanmath.ear.EarResult;
import com.smss.loanmath.ear.EffectiveAnnualRate;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.schedule.PeriodBasis;
import com.smss.loanmath.schedule.Schedule;
import com.smss.loanmath.schedule.ScheduleGenerator;
import com.smss.loanmath.schedule.ScheduleLine;
import com.smss.loanmath.schedule.ScheduleMethod;
import com.smss.loanmath.schedule.ScheduleRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.function.Executable;
import tools.jackson.databind.JsonNode;

/**
 * smss-loan-math#01 AC 7 (D-32 (c), §24.1): every golden vector in the bundle runs on every build.
 * A vector whose capability entry point is still {@link Stability#UNIMPLEMENTED} must fail
 * explicitly with {@link NotYetImplementedException}; once the entry point is implemented the same
 * test compares every stated output to the shilling. A capability without an adapter fails the
 * build, so a new vector cannot be added without being run.
 */
class GoldenVectorRunnerTest {

    /** How to run one capability: its entry point class and a vector executor. */
    private record Adapter(Class<?> entryPoint, VectorCheck check) {
    }

    @FunctionalInterface
    private interface VectorCheck {
        void run(JsonNode vector);
    }

    private static final Map<String, Adapter> ADAPTERS = Map.of(
            "SCHEDULE", new Adapter(ScheduleGenerator.class, GoldenVectorRunnerTest::checkSchedule),
            "EAR", new Adapter(EffectiveAnnualRate.class, GoldenVectorRunnerTest::checkEar));

    @TestFactory
    Stream<DynamicTest> LM01_everyGoldenVectorRuns() {
        List<JsonNode> vectors = Bundle.vectors();
        assertFalse(vectors.isEmpty());
        return vectors.stream().map(v -> DynamicTest.dynamicTest(v.get("id").asString(), run(v)));
    }

    private static Executable run(JsonNode vector) {
        return () -> {
            String capability = vector.get("capability").asString();
            Adapter adapter = ADAPTERS.get(capability);
            assertNotNull(adapter, "no golden-vector adapter for capability " + capability
                    + ": add one in GoldenVectorRunnerTest with the ticket that adds the vector");
            Api api = adapter.entryPoint().getAnnotation(Api.class);
            if (api.stability() == Stability.UNIMPLEMENTED) {
                NotYetImplementedException e = assertThrows(NotYetImplementedException.class,
                        () -> adapter.check().run(vector), vector.get("id").asString());
                assertEquals(api.ticket(), e.ticket());
            } else {
                adapter.check().run(vector);
            }
        };
    }

    // SCHEDULE (§15.1) ------------------------------------------------------------------------------

    private static void checkSchedule(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        List<LocalDate> dueDates = new ArrayList<>();
        if (in.has("dueDates")) {
            in.get("dueDates").forEach(d -> dueDates.add(LocalDate.parse(d.asString())));
        }
        RuleValue<Amount> roundingUnit = RuleValue.of("golden-vector.rounding_unit", id, money(in, "roundingUnit"));
        Schedule s = ScheduleGenerator.generate(new ScheduleRequest(
                money(in, "principal"),
                AnnualRate.of(in.get("annualRate").asString()),
                ScheduleMethod.valueOf(in.get("method").asString()),
                PeriodBasis.valueOf(in.get("periodBasis").asString()),
                in.has("periodDays") ? in.get("periodDays").asInt() : 0,
                in.get("instalments").asInt(),
                in.has("disbursementDate") ? LocalDate.parse(in.get("disbursementDate").asString()) : null,
                dueDates,
                in.has("financedFeePerInstalment") ? money(in, "financedFeePerInstalment") : Amount.zero(),
                roundingUnit));

        assertEquals(List.of(roundingUnit), s.parametersUsed(), id + " parametersUsed echoes the rounding unit");
        JsonNode out = v.get("expected");
        expectMoney(id, out, "instalmentAmount", s.instalmentAmount());
        expectMoney(id, out, "totalInterest", s.totalInterest());
        expectMoney(id, out, "totalFees", s.totalFees());
        expectMoney(id, out, "totalRepayable", s.totalRepayable());
        JsonNode lines = out.get("lines");
        assertEquals(lines.size(), s.lines().size(), id + " number of instalments");
        for (int i = 0; i < lines.size(); i++) {
            JsonNode e = lines.get(i);
            ScheduleLine l = s.lines().get(i);
            String at = id + " instalment " + e.get("number").asInt();
            assertEquals(e.get("number").asInt(), l.number(), at);
            expectMoney(at, e, "interest", l.interest());
            expectMoney(at, e, "principal", l.principal());
            expectMoney(at, e, "fee", l.fee());
            expectMoney(at, e, "instalment", l.instalment());
            expectMoney(at, e, "balanceAfter", l.balanceAfter());
            if (e.has("dueDate")) {
                assertEquals(LocalDate.parse(e.get("dueDate").asString()), l.dueDate(), at + " dueDate");
            }
        }
    }

    // EAR (§15.6) -----------------------------------------------------------------------------------

    private static void checkEar(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        List<CashFlow> flows = new ArrayList<>();
        in.get("cashFlows").forEach(f -> flows.add(new CashFlow(f.get("period").asInt(), money(f, "amount"))));
        String method = in.has("method") ? in.get("method").asString() : "SRS-15.6-IRR";
        EarResult r = EffectiveAnnualRate.compute(new EarRequest(money(in, "netAmountReceived"), flows,
                in.get("periodsPerYear").asInt(), RuleValue.of("golden-vector.ear_method", id, method)));

        JsonNode out = v.get("expected");
        expectPercent(id, out, "periodicRatePercent", r.periodicRate());
        expectPercent(id, out, "nominalAnnualRatePercent", r.nominalAnnualRate());
        expectPercent(id, out, "effectiveAnnualRatePercent", r.effectiveAnnualRate());
    }

    // helpers ---------------------------------------------------------------------------------------

    private static Amount money(JsonNode node, String field) {
        return Amount.of(node.get(field).asString());
    }

    /** Money must match exactly (to the shilling and beyond) when the vector states it. */
    private static void expectMoney(String at, JsonNode expected, String field, Amount actual) {
        if (expected.has(field)) {
            assertEquals(Amount.of(expected.get(field).asString()), actual, at + " " + field);
        }
    }

    /** A percent matches after half-up rounding of the actual fraction × 100 to the stated decimals. */
    private static void expectPercent(String at, JsonNode expected, String field, BigDecimal actualFraction) {
        BigDecimal want = new BigDecimal(expected.get(field).asString());
        BigDecimal got = actualFraction.movePointRight(2).setScale(want.scale(), RoundingMode.HALF_UP);
        assertEquals(want, got, at + " " + field);
    }
}
