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
import com.smss.loanmath.accrual.DatedAccrualStop;
import com.smss.loanmath.allocation.AllocationLine;
import com.smss.loanmath.allocation.AllocationRequest;
import com.smss.loanmath.allocation.AllocationResult;
import com.smss.loanmath.allocation.AllocationStep;
import com.smss.loanmath.allocation.ComponentAmounts;
import com.smss.loanmath.allocation.InstalmentAllocation;
import com.smss.loanmath.allocation.InstalmentBalance;
import com.smss.loanmath.allocation.InstalmentStatus;
import com.smss.loanmath.allocation.RepaymentAllocation;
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
import com.smss.loanmath.penalty.LatePenalty;
import com.smss.loanmath.penalty.OverdueAmounts;
import com.smss.loanmath.penalty.PenaltyBasis;
import com.smss.loanmath.penalty.PenaltyCapScope;
import com.smss.loanmath.penalty.PenaltyRate;
import com.smss.loanmath.penalty.PenaltyRatePeriod;
import com.smss.loanmath.penalty.PenaltyRequest;
import com.smss.loanmath.penalty.PenaltyResult;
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
import com.smss.loanmath.recalculation.Adjustment;
import com.smss.loanmath.recalculation.AdjustmentComponent;
import com.smss.loanmath.recalculation.BackDatedPayment;
import com.smss.loanmath.recalculation.BackDatedRecalculation;
import com.smss.loanmath.recalculation.DayDpd;
import com.smss.loanmath.recalculation.LoanEvent;
import com.smss.loanmath.recalculation.LoanEventType;
import com.smss.loanmath.recalculation.PenaltyTerms;
import com.smss.loanmath.recalculation.PostedDay;
import com.smss.loanmath.recalculation.RecalculationRequest;
import com.smss.loanmath.recalculation.RecalculationResult;
import com.smss.loanmath.schedule.PeriodBasis;
import com.smss.loanmath.schedule.Schedule;
import com.smss.loanmath.schedule.ScheduleGenerator;
import com.smss.loanmath.schedule.ScheduleLine;
import com.smss.loanmath.schedule.ScheduleMethod;
import com.smss.loanmath.schedule.ScheduleRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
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

    private static final Map<String, Adapter> ADAPTERS = Map.ofEntries(
            Map.entry("SCHEDULE", new Adapter(ScheduleGenerator.class, GoldenVectorRunnerTest::checkSchedule)),
            Map.entry("ACCRUAL", new Adapter(DailyAccrual.class, GoldenVectorRunnerTest::checkAccrual)),
            Map.entry("DPD", new Adapter(DaysPastDue.class, GoldenVectorRunnerTest::checkDpd)),
            Map.entry("CLASSIFICATION", new Adapter(PortfolioQuality.class, GoldenVectorRunnerTest::checkClassification)),
            Map.entry("PROVISIONING", new Adapter(PortfolioQuality.class, GoldenVectorRunnerTest::checkProvisioning)),
            Map.entry("PAR", new Adapter(PortfolioQuality.class, GoldenVectorRunnerTest::checkPar)),
            Map.entry("EAR", new Adapter(EffectiveAnnualRate.class, GoldenVectorRunnerTest::checkEar)),
            Map.entry("PAYOFF", new Adapter(PayoffQuote.class, GoldenVectorRunnerTest::checkPayoff)),
            Map.entry("PENALTY", new Adapter(LatePenalty.class, GoldenVectorRunnerTest::checkPenalty)),
            Map.entry("ALLOCATION", new Adapter(RepaymentAllocation.class, GoldenVectorRunnerTest::checkAllocation)),
            Map.entry("BACK_DATED_RECALCULATION", new Adapter(BackDatedRecalculation.class, GoldenVectorRunnerTest::checkBackDated)),
            Map.entry("LIQUIDITY", new Adapter(CapitalAndLiquidity.class, GoldenVectorRunnerTest::checkLiquidity)),
            Map.entry("CORE_CAPITAL", new Adapter(CapitalAndLiquidity.class, GoldenVectorRunnerTest::checkCoreCapital)));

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
        RuleValue<Boolean> accrueAfterMaturity = in.has("accrueAfterMaturity")
                ? RuleValue.of("golden-vector.accrue_after_maturity", id, in.get("accrueAfterMaturity").asBoolean()) : null;
        Payoff r = PayoffQuote.quote(new PayoffRequest(
                LocalDate.parse(in.get("payoffDate").asString()),
                money(in, "principalOutstanding"),
                AnnualRate.of(in.get("annualRate").asString()),
                LocalDate.parse(in.get("interestAccruedFrom").asString()),
                LocalDate.parse(in.get("nextDueDate").asString()),
                money(in, "nextScheduledInterest"),
                in.has("interestOverdue") ? money(in, "interestOverdue") : Amount.zero(),
                in.has("feesDue") ? money(in, "feesDue") : Amount.zero(),
                in.has("penaltiesDue") ? money(in, "penaltiesDue") : Amount.zero(),
                datedStop(in), accrueAfterMaturity));

        JsonNode out = v.get("expected");
        expectMoney(id, out, "principal", r.principal());
        expectMoney(id, out, "interestOverdue", r.interestOverdue());
        expectMoney(id, out, "interestAccrued", r.interestAccrued());
        expectMoney(id, out, "fees", r.fees());
        expectMoney(id, out, "penalties", r.penalties());
        expectMoney(id, out, "total", r.total());
        assertEquals(accrueAfterMaturity == null ? List.of() : List.of(accrueAfterMaturity), r.parametersUsed(),
                id + " parametersUsed echoes accrueAfterMaturity when given, nothing else");
    }

    /** Optional {@code accrualStoppedFrom}: {reason, effectiveFrom}. */
    private static DatedAccrualStop datedStop(JsonNode in) {
        if (!in.has("accrualStoppedFrom")) {
            return null;
        }
        JsonNode s = in.get("accrualStoppedFrom");
        return new DatedAccrualStop(AccrualStop.valueOf(s.get("reason").asString()), LocalDate.parse(s.get("effectiveFrom").asString()));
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

    // PENALTY and ALLOCATION (smss-loan-math#08, G7) ------------------------------------------------

    /** Runs LatePenalty once per day in order, carrying chargedAfter into the next day's chargedToDate. */
    private static void checkPenalty(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        JsonNode o = in.get("overdue");
        OverdueAmounts overdue = new OverdueAmounts(money(o, "principal"), money(o, "interest"), money(o, "fees"));
        RuleValue<Integer> grace = RuleValue.of("golden-vector.penalty.grace_days", id, in.get("graceDays").asInt());
        RuleValue<PenaltyBasis> basis = RuleValue.of("golden-vector.penalty.basis", id, PenaltyBasis.valueOf(in.get("basis").asString()));
        RuleValue<PenaltyRate> rate = RuleValue.of("golden-vector.penalty.rate", id, new PenaltyRate(
                new BigDecimal(in.get("rate").asString()), PenaltyRatePeriod.valueOf(in.get("ratePeriod").asString())));
        RuleValue<Amount> cap = RuleValue.of("golden-vector.penalty.cap", id, money(in, "cap"));
        Amount charged = money(in, "chargedToDate");
        JsonNode want = v.get("expected").get("days");
        assertEquals(in.get("days").size(), want.size(), id + " days");
        for (int i = 0; i < want.size(); i++) {
            JsonNode day = in.get("days").get(i);
            JsonNode e = want.get(i);
            PenaltyResult r = LatePenalty.charge(new PenaltyRequest(LocalDate.parse(day.get("date").asString()), overdue,
                    day.get("daysLate").asInt(), charged, grace, basis, rate, cap));
            String at = id + " " + e.get("date").asString();
            assertEquals(LocalDate.parse(e.get("date").asString()), r.date(), at);
            expectMoney(at, e, "penalty", r.penalty());
            expectMoney(at, e, "chargedAfter", r.chargedAfter());
            assertEquals(e.get("withinGrace").asBoolean(), r.withinGrace(), at + " withinGrace");
            assertEquals(e.get("capped").asBoolean(), r.capped(), at + " capped");
            assertEquals(List.of(grace, basis, rate, cap), r.parametersUsed(), at + " parametersUsed");
            charged = r.chargedAfter();
        }
    }

    private static void checkAllocation(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        List<AllocationStep> steps = new ArrayList<>();
        in.get("order").forEach(s -> steps.add(AllocationStep.valueOf(s.asString())));
        RuleValue<List<AllocationStep>> order = RuleValue.of("golden-vector.allocation_order", id, steps);
        List<InstalmentBalance> instalments = new ArrayList<>();
        in.get("instalments").forEach(i -> instalments.add(new InstalmentBalance(i.get("number").asInt(),
                LocalDate.parse(i.get("dueDate").asString()), components(i.get("outstanding")), money(i, "paidBefore"))));
        AllocationResult r = RepaymentAllocation.allocate(new AllocationRequest(LocalDate.parse(in.get("valueDate").asString()),
                LocalDate.parse(in.get("currentDueThrough").asString()), money(in, "payment"), instalments, order));

        JsonNode out = v.get("expected");
        List<AllocationLine> lines = new ArrayList<>();
        out.get("lines").forEach(l -> lines.add(new AllocationLine(AllocationStep.valueOf(l.get("step").asString()),
                l.get("instalment").asInt(), money(l, "amount"))));
        assertEquals(lines, r.lines(), id + " lines");
        assertEquals(out.get("instalments").size(), r.instalments().size(), id + " instalments");
        for (int i = 0; i < r.instalments().size(); i++) {
            JsonNode e = out.get("instalments").get(i);
            InstalmentAllocation a = r.instalments().get(i);
            String at = id + " instalment " + e.get("number").asInt();
            assertEquals(e.get("number").asInt(), a.number(), at);
            assertEquals(InstalmentStatus.valueOf(e.get("status").asString()), a.status(), at + " status");
            assertEquals(components(e.get("paid")), a.paid(), at + " paid");
            assertEquals(components(e.get("remaining")), a.remaining(), at + " remaining");
        }
        expectMoney(id, out, "allocated", r.allocated());
        expectMoney(id, out, "overpayment", r.overpayment());
        assertEquals(List.of(order), r.parametersUsed(), id + " parametersUsed echoes the order");
    }

    private static ComponentAmounts components(JsonNode c) {
        return new ComponentAmounts(money(c, "interest"), money(c, "fees"), money(c, "penalties"), money(c, "principal"));
    }

    // BACK_DATED_RECALCULATION (§15.3, smss-loan-math#09) ------------------------------------------

    private static void checkBackDated(JsonNode v) {
        String id = v.get("id").asString();
        JsonNode in = v.get("inputs");
        JsonNode p = in.get("payment");
        List<ScheduleLine> lines = new ArrayList<>();
        in.get("schedule").forEach(l -> lines.add(new ScheduleLine(l.get("number").asInt(), LocalDate.parse(l.get("dueDate").asString()),
                money(l, "interest"), money(l, "principal"), money(l, "fee"),
                money(l, "interest").plus(money(l, "principal")).plus(money(l, "fee")), Amount.zero())));
        List<LoanEvent> history = new ArrayList<>();
        in.get("history").forEach(e -> history.add(new LoanEvent(LocalDate.parse(e.get("valueDate").asString()),
                LoanEventType.valueOf(e.get("type").asString()), money(e, "amount"))));
        List<PostedDay> posted = new ArrayList<>();
        in.get("posted").forEach(d -> posted.add(new PostedDay(LocalDate.parse(d.get("date").asString()), money(d, "accruedInterest"),
                money(d, "penalty"), d.get("daysPastDue").asInt())));
        List<AllocationStep> steps = new ArrayList<>();
        in.get("order").forEach(s -> steps.add(AllocationStep.valueOf(s.asString())));
        RuleValue<Amount> tau = RuleValue.of("golden-vector.unpaid_tolerance", id, money(in, "unpaidTolerance"));
        RuleValue<List<AllocationStep>> order = RuleValue.of("golden-vector.allocation_order", id, steps);
        PenaltyTerms penalty = null;
        if (in.has("penalty")) {
            JsonNode t = in.get("penalty");
            penalty = new PenaltyTerms(RuleValue.of("golden-vector.penalty.grace_days", id, t.get("graceDays").asInt()),
                    RuleValue.of("golden-vector.penalty.basis", id, PenaltyBasis.valueOf(t.get("basis").asString())),
                    RuleValue.of("golden-vector.penalty.rate", id, new PenaltyRate(new BigDecimal(t.get("rate").asString()),
                            PenaltyRatePeriod.valueOf(t.get("ratePeriod").asString()))),
                    RuleValue.of("golden-vector.penalty.cap", id, money(t, "cap")),
                    RuleValue.of("golden-vector.penalty.cap_scope", id, PenaltyCapScope.valueOf(t.get("capScope").asString())));
        }
        RecalculationResult r = BackDatedRecalculation.recalculate(new RecalculationRequest(
                new BackDatedPayment(p.get("paymentRef").asString(), LocalDate.parse(p.get("valueDate").asString()), money(p, "amount")),
                LocalDate.parse(in.get("lastProcessedDate").asString()), LocalDate.parse(in.get("postingDate").asString()),
                YearMonth.parse(in.get("accountingPeriod").asString()), AnnualRate.of(in.get("annualRate").asString()),
                in.has("accrualStop") ? AccrualStop.valueOf(in.get("accrualStop").asString()) : AccrualStop.NONE,
                new Schedule(Amount.zero(), lines, Amount.zero(), Amount.zero(), Amount.zero(), List.of()),
                history, posted, tau, penalty, order, datedStop(in),
                RuleValue.of("golden-vector.accrue_after_maturity", id, in.get("accrueAfterMaturity").asBoolean())));

        JsonNode out = v.get("expected");
        assertEquals(out.get("recalculated").asBoolean(), r.recalculated(), id + " recalculated");
        List<Adjustment> adjustments = new ArrayList<>();
        out.get("adjustments").forEach(a -> adjustments.add(new Adjustment(AdjustmentComponent.valueOf(a.get("component").asString()),
                money(a, "delta"), LocalDate.parse(a.get("valueDate").asString()), LocalDate.parse(a.get("postingDate").asString()),
                YearMonth.parse(a.get("accountingPeriod").asString()))));
        assertEquals(adjustments, r.adjustments(), id + " adjustments");
        List<DayDpd> dpd = new ArrayList<>();
        out.get("recomputedDpd").forEach(d -> dpd.add(new DayDpd(LocalDate.parse(d.get("date").asString()), d.get("daysPastDue").asInt())));
        assertEquals(dpd, r.recomputedDpd(), id + " recomputedDpd");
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
