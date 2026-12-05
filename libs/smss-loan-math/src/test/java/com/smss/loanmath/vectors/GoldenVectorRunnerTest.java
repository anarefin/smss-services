package com.smss.loanmath.vectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.NotYetImplementedException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.accrual.AccrualRequest;
import com.smss.loanmath.accrual.AccrualResult;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DailyAccrual;
import com.smss.loanmath.capital.CapitalAndLiquidity;
import com.smss.loanmath.capital.CoreCapitalRequest;
import com.smss.loanmath.capital.CoreCapitalResult;
import com.smss.loanmath.capital.LiquidityRequest;
import com.smss.loanmath.capital.LiquidityResult;
import com.smss.loanmath.dpd.DaysPastDue;
import com.smss.loanmath.dpd.DpdRequest;
import com.smss.loanmath.dpd.DpdResult;
import com.smss.loanmath.dpd.InstalmentDue;
import com.smss.loanmath.ear.CashFlow;
import com.smss.loanmath.ear.EarRequest;
import com.smss.loanmath.ear.EarResult;
import com.smss.loanmath.ear.EffectiveAnnualRate;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.payoff.Payoff;
import com.smss.loanmath.payoff.PayoffQuote;
import com.smss.loanmath.payoff.PayoffRequest;
import com.smss.loanmath.portfolio.ClassBand;
import com.smss.loanmath.portfolio.ClassificationRequest;
import com.smss.loanmath.portfolio.ClassificationResult;
import com.smss.loanmath.portfolio.LoanAtRisk;
import com.smss.loanmath.portfolio.LoanClass;
import com.smss.loanmath.portfolio.LoanExposure;
import com.smss.loanmath.portfolio.LoanProvision;
import com.smss.loanmath.portfolio.ParPoint;
import com.smss.loanmath.portfolio.ParRequest;
import com.smss.loanmath.portfolio.ParResult;
import com.smss.loanmath.portfolio.PortfolioQuality;
import com.smss.loanmath.portfolio.ProvisionRequest;
import com.smss.loanmath.portfolio.ProvisionResult;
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
import java.util.EnumMap;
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
            "ACCRUAL", new Adapter(DailyAccrual.class, GoldenVectorRunnerTest::checkAccrual),
            "DPD", new Adapter(DaysPastDue.class, GoldenVectorRunnerTest::checkDpd),
            "CLASSIFICATION", new Adapter(PortfolioQuality.class, GoldenVectorRunnerTest::checkClassification),
            "PROVISIONING", new Adapter(PortfolioQuality.class, GoldenVectorRunnerTest::checkProvisioning),
            "PAR", new Adapter(PortfolioQuality.class, GoldenVectorRunnerTest::checkPar),
            "EAR", new Adapter(EffectiveAnnualRate.class, GoldenVectorRunnerTest::checkEar),
            "PAYOFF", new Adapter(PayoffQuote.class, GoldenVectorRunnerTest::checkPayoff),
            "LIQUIDITY", new Adapter(CapitalAndLiquidity.class, GoldenVectorRunnerTest::checkLiquidity),
            "CORE_CAPITAL", new Adapter(CapitalAndLiquidity.class, GoldenVectorRunnerTest::checkCoreCapital));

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

    // ACCRUAL (§15.2) ------------------------------------------------------------------------------

    /** Runs the entry point day by day from the day after periodStart to dueDate, carrying the totals. */
    private static void checkAccrual(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        JsonNode out = v.get("expected");
        LocalDate due = LocalDate.parse(in.get("dueDate").asString());
        Amount scheduled = money(in, "scheduledInterestDue");
        AccrualStop stop = in.has("stop") ? AccrualStop.valueOf(in.get("stop").asString()) : AccrualStop.NONE;
        BigDecimal accrued = in.has("accruedBefore") ? new BigDecimal(in.get("accruedBefore").asString()) : BigDecimal.ZERO;
        Amount posted = in.has("postedBefore") ? money(in, "postedBefore") : Amount.zero();
        List<Amount> dailyPosted = new ArrayList<>();
        AccrualResult r = null;
        for (LocalDate d = LocalDate.parse(in.get("periodStart").asString()).plusDays(1); !d.isAfter(due); d = d.plusDays(1)) {
            boolean dueDay = d.equals(due);
            r = DailyAccrual.accrue(new AccrualRequest(d, money(in, "outstandingPrincipal"),
                    AnnualRate.of(in.get("annualRate").asString()), accrued, posted, dueDay ? scheduled : null, stop));
            assertEquals(new BigDecimal(out.get("dailyAccrual").asString()), r.dailyAccrual(), id + " " + d + " dailyAccrual");
            assertEquals(stop, r.stoppedBecause(), id + " " + d + " stoppedBecause");
            if (!dueDay) {
                assertEquals(Amount.zero(), r.trueUp(), id + " " + d + " no true-up before the due date");
            }
            dailyPosted.add(r.postedAmount());
            accrued = r.accruedAfter();
            posted = r.postedAfter();
        }
        assertNotNull(r, id + " runs at least one day");
        assertEquals(out.get("days").asInt(), dailyPosted.size(), id + " days");
        List<Amount> want = new ArrayList<>();
        out.get("dailyPostedAmounts").forEach(a -> want.add(Amount.of(a.asString())));
        assertEquals(want, dailyPosted, id + " dailyPostedAmounts");
        assertEquals(new BigDecimal(out.get("accruedAtDueDate").asString()), r.accruedAfter(), id + " accruedAtDueDate");
        expectMoney(id, out, "trueUp", r.trueUp());
        expectMoney(id, out, "postedAtDueDate", r.postedAfter());
        assertEquals(AccrualStop.valueOf(out.get("stoppedBecause").asString()), r.stoppedBecause(), id + " stoppedBecause");
    }

    // DPD (§15.4) -----------------------------------------------------------------------------------

    private static void checkDpd(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        List<InstalmentDue> instalments = new ArrayList<>();
        in.get("instalments").forEach(i -> instalments.add(new InstalmentDue(i.get("number").asInt(),
                LocalDate.parse(i.get("dueDate").asString()), money(i, "unpaid"))));
        RuleValue<Amount> tau = RuleValue.of("golden-vector.unpaid_tolerance", id, money(in, "unpaidTolerance"));
        DpdResult r = DaysPastDue.compute(new DpdRequest(LocalDate.parse(in.get("asOf").asString()), instalments, tau));

        JsonNode out = v.get("expected");
        assertEquals(out.get("daysPastDue").asInt(), r.daysPastDue(), id + " daysPastDue");
        JsonNode driver = out.get("oldestUnpaidInstalment");
        assertEquals(driver.isNull() ? null : driver.asInt(), r.oldestUnpaidInstalment(), id + " oldestUnpaidInstalment");
        assertEquals(List.of(tau), r.parametersUsed(), id + " parametersUsed echoes τ");
    }

    // CLASSIFICATION, PROVISIONING, PAR (§15.5) ----------------------------------------------------

    private static void checkClassification(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        List<ClassBand> bandList = new ArrayList<>();
        in.get("bands").forEach(b -> bandList.add(new ClassBand(LoanClass.valueOf(b.get("class").asString()),
                b.get("fromDpd").asInt(), b.get("toDpd").isNull() ? null : b.get("toDpd").asInt())));
        RuleValue<List<ClassBand>> bands = RuleValue.of("golden-vector.class_bands", id, bandList);
        LocalDate asOf = LocalDate.parse(in.get("asOf").asString());
        JsonNode out = v.get("expected");
        int n = 0;
        for (JsonNode loan : in.get("loans")) {
            ClassificationRequest req = new ClassificationRequest(loan.get("loanId").asString(), asOf,
                    loan.get("daysPastDue").asInt(), bands, loan.has("restructuredHeldClass")
                            ? LoanClass.valueOf(loan.get("restructuredHeldClass").asString()) : null);
            if (out.has("errorCode")) {
                assertEquals(out.get("errorCode").asString(), assertThrows(LoanMathInputException.class,
                        () -> PortfolioQuality.classify(req), id).code(), id + " errorCode");
                continue;
            }
            ClassificationResult r = PortfolioQuality.classify(req);
            JsonNode want = out.get("results").get(n++);
            String at = id + " " + want.get("loanId").asString();
            assertEquals(want.get("loanId").asString(), r.loanId(), at);
            assertEquals(LoanClass.valueOf(want.get("loanClass").asString()), r.loanClass(), at + " loanClass");
            assertEquals(want.get("heldForRestructure").asBoolean(), r.heldForRestructure(), at + " heldForRestructure");
            assertEquals(List.of(bands), r.parametersUsed(), at + " parametersUsed echoes the bands");
        }
    }

    private static void checkProvisioning(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        Map<LoanClass, BigDecimal> rateMap = new EnumMap<>(LoanClass.class);
        in.get("rates").properties().forEach(e -> rateMap.put(LoanClass.valueOf(e.getKey()), new BigDecimal(e.getValue().asString())));
        RuleValue<Map<LoanClass, BigDecimal>> rates = RuleValue.of("golden-vector.provision_rates", id, rateMap);
        List<LoanExposure> loans = new ArrayList<>();
        in.get("loans").forEach(l -> loans.add(new LoanExposure(l.get("loanId").asString(), money(l, "outstandingPrincipal"),
                LoanClass.valueOf(l.get("loanClass").asString()))));
        ProvisionResult r = PortfolioQuality.provision(new ProvisionRequest(loans, rates));

        JsonNode out = v.get("expected");
        assertEquals(out.get("loans").size(), r.loans().size(), id + " loans");
        for (int i = 0; i < r.loans().size(); i++) {
            LoanProvision p = r.loans().get(i);
            JsonNode want = out.get("loans").get(i);
            assertEquals(want.get("loanId").asString(), p.loanId(), id + " loanId");
            expectMoney(id + " " + p.loanId(), want, "required", p.required());
        }
        expectMoney(id, out, "total", r.total());
        assertEquals(List.of(rates), r.parametersUsed(), id + " parametersUsed echoes the rates");
    }

    private static void checkPar(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        List<LoanAtRisk> loans = new ArrayList<>();
        in.get("loans").forEach(l -> loans.add(new LoanAtRisk(l.get("loanId").asString(), money(l, "outstandingPrincipal"),
                l.get("daysPastDue").asInt())));
        List<Integer> thresholds = new ArrayList<>();
        in.get("thresholds").forEach(x -> thresholds.add(x.asInt()));
        ParResult r = PortfolioQuality.portfolioAtRisk(new ParRequest(LocalDate.parse(in.get("asOf").asString()), loans, thresholds));

        JsonNode out = v.get("expected");
        expectMoney(id, out, "totalOutstandingPrincipal", r.totalOutstandingPrincipal());
        assertEquals(out.get("points").size(), r.points().size(), id + " points");
        for (int i = 0; i < r.points().size(); i++) {
            ParPoint p = r.points().get(i);
            JsonNode want = out.get("points").get(i);
            String at = id + " PAR" + want.get("threshold").asInt();
            assertEquals(want.get("threshold").asInt(), p.threshold(), at);
            expectMoney(at, want, "atRiskPrincipal", p.atRiskPrincipal());
            assertEquals(new BigDecimal(want.get("ratio").asString()), p.ratio(), at + " ratio");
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

    // PAYOFF (§15.7) --------------------------------------------------------------------------------

    private static void checkPayoff(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        Payoff r = PayoffQuote.quote(new PayoffRequest(
                LocalDate.parse(in.get("payoffDate").asString()),
                money(in, "principalOutstanding"),
                AnnualRate.of(in.get("annualRate").asString()),
                LocalDate.parse(in.get("interestAccruedFrom").asString()),
                LocalDate.parse(in.get("nextDueDate").asString()),
                money(in, "nextScheduledInterest"),
                in.has("interestOverdue") ? money(in, "interestOverdue") : Amount.zero(),
                in.has("feesDue") ? money(in, "feesDue") : Amount.zero(),
                in.has("penaltiesDue") ? money(in, "penaltiesDue") : Amount.zero()));

        JsonNode out = v.get("expected");
        expectMoney(id, out, "principal", r.principal());
        expectMoney(id, out, "interestOverdue", r.interestOverdue());
        expectMoney(id, out, "interestAccrued", r.interestAccrued());
        expectMoney(id, out, "fees", r.fees());
        expectMoney(id, out, "penalties", r.penalties());
        expectMoney(id, out, "total", r.total());
        assertEquals(List.of(), r.parametersUsed(), id + " parametersUsed is empty: the payoff takes no rule value");
    }

    // LIQUIDITY and CORE_CAPITAL (§15.8) -----------------------------------------------------------

    private static void checkLiquidity(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        LiquidityResult r = CapitalAndLiquidity.liquidAssetsRatio(new LiquidityRequest(
                money(in, "cash"),
                money(in, "bankBalances"),
                money(in, "segregatedCollateralAccount"),
                money(in, "eligibleTreasuryBillsAndBonds"),
                money(in, "totalAssets")));

        JsonNode out = v.get("expected");
        expectMoney(id, out, "liquidAssets", r.liquidAssets());
        expectMoney(id, out, "totalAssets", r.totalAssets());
        assertEquals(new BigDecimal(out.get("liquidAssetsRatio").asString()), r.liquidAssetsRatio(),
                id + " liquidAssetsRatio");
        assertEquals(List.of(), r.parametersUsed(), id + " parametersUsed is empty: the ratio takes no rule value");
    }

    private static void checkCoreCapital(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        RuleValue<Amount> minimum = RuleValue.of("golden-vector.minimum_core_capital", id, money(in, "minimumCapital"));
        CoreCapitalResult r = CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(
                money(in, "paidUpShareCapital"),
                money(in, "capitalGrants"),
                money(in, "reserves"),
                money(in, "retainedEarnings"),
                minimum));

        JsonNode out = v.get("expected");
        expectMoney(id, out, "coreCapital", r.coreCapital());
        expectMoney(id, out, "minimumCapital", r.minimumCapital());
        expectMoney(id, out, "surplusOrShortfall", r.surplusOrShortfall());
        assertEquals(out.get("meetsMinimum").asBoolean(), r.meetsMinimum(), id + " meetsMinimum");
        assertEquals(List.of(minimum), r.parametersUsed(), id + " parametersUsed echoes the minimum (BR-FIN-002)");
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
