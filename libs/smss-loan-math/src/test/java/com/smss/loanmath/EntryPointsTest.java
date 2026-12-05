package com.smss.loanmath;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.accrual.AccrualRequest;
import com.smss.loanmath.accrual.AccrualStop;
import com.smss.loanmath.accrual.DailyAccrual;
import com.smss.loanmath.allocation.AllocationRequest;
import com.smss.loanmath.allocation.AllocationStep;
import com.smss.loanmath.allocation.ComponentAmounts;
import com.smss.loanmath.allocation.InstalmentBalance;
import com.smss.loanmath.allocation.RepaymentAllocation;
import com.smss.loanmath.capital.CapitalAndLiquidity;
import com.smss.loanmath.penalty.LatePenalty;
import com.smss.loanmath.penalty.OverdueAmounts;
import com.smss.loanmath.penalty.PenaltyBasis;
import com.smss.loanmath.penalty.PenaltyRate;
import com.smss.loanmath.penalty.PenaltyRatePeriod;
import com.smss.loanmath.penalty.PenaltyRequest;
import com.smss.loanmath.capital.CoreCapitalRequest;
import com.smss.loanmath.capital.LiquidityRequest;
import com.smss.loanmath.dpd.DaysPastDue;
import com.smss.loanmath.dpd.DpdRequest;
import com.smss.loanmath.dpd.InstalmentDue;
import com.smss.loanmath.ear.CashFlow;
import com.smss.loanmath.ear.EarRequest;
import com.smss.loanmath.ear.EffectiveAnnualRate;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import com.smss.loanmath.payoff.PayoffQuote;
import com.smss.loanmath.payoff.PayoffRequest;
import com.smss.loanmath.portfolio.ClassBand;
import com.smss.loanmath.portfolio.ClassificationRequest;
import com.smss.loanmath.portfolio.LoanAtRisk;
import com.smss.loanmath.portfolio.LoanClass;
import com.smss.loanmath.portfolio.LoanExposure;
import com.smss.loanmath.portfolio.ParRequest;
import com.smss.loanmath.portfolio.PortfolioQuality;
import com.smss.loanmath.portfolio.ProvisionRequest;
import com.smss.loanmath.recalculation.BackDatedPayment;
import com.smss.loanmath.recalculation.BackDatedRecalculation;
import com.smss.loanmath.recalculation.RecalculationRequest;
import com.smss.loanmath.schedule.PeriodBasis;
import com.smss.loanmath.schedule.Schedule;
import com.smss.loanmath.schedule.ScheduleGenerator;
import com.smss.loanmath.schedule.ScheduleLine;
import com.smss.loanmath.schedule.ScheduleMethod;
import com.smss.loanmath.schedule.ScheduleRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * smss-loan-math#01 AC 2: one entry point per §15 capability (15.1–15.8) with inputs and outputs in
 * domain terms; unimplemented entry points fail explicitly (NotYetImplementedException naming the
 * delivering ticket) rather than return values.
 */
class EntryPointsTest {

    private static final LocalDate D = LocalDate.of(2026, 12, 5);
    private static final RuleValue<Amount> UNIT = RuleValue.of("product.rounding_unit", "1", Amount.of(100));
    private static final RuleValue<Amount> TAU = RuleValue.of("loan.unpaid_tolerance", "1", Amount.zero());

    private record Call(String section, String ticket, Executable call) {
    }

    private static List<Call> calls() {
        Amount p = Amount.of(1000000);
        AnnualRate r = AnnualRate.of("0.36");
        ScheduleRequest schedule = new ScheduleRequest(p, r, ScheduleMethod.ANNUITY, PeriodBasis.MONTHLY, 0, 6, null,
                List.of(), Amount.zero(), UNIT);
        Schedule generated = new Schedule(Amount.of(184600),
                List.of(new ScheduleLine(1, D, Amount.of(30000), Amount.of(154600), Amount.zero(), Amount.of(184600),
                        Amount.of(845400))),
                Amount.of(30000), Amount.zero(), Amount.of(184600), List.of(UNIT));
        return List.of(
                new Call("15.1", "smss-loan-math#02", () -> ScheduleGenerator.generate(schedule)),
                new Call("15.2", "smss-loan-math#03", () -> DailyAccrual.accrue(new AccrualRequest(D, p, r,
                        BigDecimal.ZERO, Amount.zero(), null, AccrualStop.NONE))),
                new Call("15.3", "smss-loan-math#09", () -> BackDatedRecalculation.recalculate(new RecalculationRequest(
                        new BackDatedPayment("PAY-1", D, Amount.of(184600)), D.minusDays(1), D, YearMonth.from(D), r,
                        AccrualStop.NONE, generated, List.of(), List.of(), TAU, null,
                        RuleValue.of("loan.allocation_order", "1", List.of(AllocationStep.OVERDUE_INTEREST)), null,
                        RuleValue.of("loan.accrue_after_maturity", "1", false)))),
                // §15.3 supporting pure functions (penalty, allocation), decision G7
                new Call("15.3", "smss-loan-math#08", () -> LatePenalty.charge(new PenaltyRequest(D,
                        new OverdueAmounts(Amount.of(154600), Amount.zero(), Amount.zero()), 10, Amount.zero(),
                        RuleValue.of("product.penalty.grace_days", "1", 3),
                        RuleValue.of("product.penalty.basis", "1", PenaltyBasis.OVERDUE_PRINCIPAL),
                        RuleValue.of("product.penalty.rate", "1", new PenaltyRate(new BigDecimal("0.001"), PenaltyRatePeriod.PER_DAY)),
                        RuleValue.of("product.penalty.cap", "1", Amount.of(10000))))),
                new Call("15.3", "smss-loan-math#08", () -> RepaymentAllocation.allocate(new AllocationRequest(D, D,
                        Amount.of(184600), List.of(new InstalmentBalance(1, D, new ComponentAmounts(Amount.of(30000), Amount.zero(),
                                Amount.zero(), Amount.of(154600)), Amount.zero())),
                        RuleValue.of("loan.allocation_order", "1", List.of(AllocationStep.CURRENT_INTEREST))))),
                new Call("15.4", "smss-loan-math#04", () -> DaysPastDue.compute(new DpdRequest(D,
                        List.of(new InstalmentDue(1, D.minusDays(10), Amount.of(184600))), TAU))),
                new Call("15.5", "smss-loan-math#05", () -> PortfolioQuality.classify(new ClassificationRequest("L-1", D, 10,
                        RuleValue.of("loan.class_bands.general", "1", List.of(new ClassBand(LoanClass.CURRENT, 0, null))), null))),
                new Call("15.5", "smss-loan-math#05", () -> PortfolioQuality.provision(new ProvisionRequest(
                        List.of(new LoanExposure("L-1", p, LoanClass.CURRENT)),
                        RuleValue.of("loan.provision_rates", "1", Map.of(LoanClass.CURRENT, new BigDecimal("0.01")))))),
                new Call("15.5", "smss-loan-math#05", () -> PortfolioQuality.portfolioAtRisk(new ParRequest(D,
                        List.of(new LoanAtRisk("L-1", p, 31)), List.of(1, 30, 60, 90)))),
                new Call("15.6", "smss-loan-math#07", () -> EffectiveAnnualRate.compute(new EarRequest(Amount.of(980000),
                        List.of(new CashFlow(1, Amount.of(1078000))), 12, RuleValue.of("kfs.ear_method", "1", "SRS-15.6-IRR")))),
                new Call("15.7", "smss-loan-math#06", () -> PayoffQuote.quote(new PayoffRequest(D, Amount.of(686162), r,
                        D.minusDays(10), D.plusDays(20), Amount.of(20585), Amount.zero(), Amount.zero(), Amount.zero()))),
                new Call("15.8", "smss-loan-math#10", () -> CapitalAndLiquidity.liquidAssetsRatio(new LiquidityRequest(
                        p, p, p, p, Amount.of(10000000)))),
                new Call("15.8", "smss-loan-math#10", () -> CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(
                        p, p, p, Amount.of(-5), RuleValue.of("finance.minimum_core_capital", "1", Amount.of(20000000))))));
    }

    @Test
    void LM01_everySection15CapabilityHasAnEntryPoint() {
        List<String> sections = new ArrayList<>(calls().stream().map(Call::section).distinct().toList());
        assertEquals(List.of("15.1", "15.2", "15.3", "15.4", "15.5", "15.6", "15.7", "15.8"), sections);
    }

    /** Tickets whose capability has shipped; their entry points return results (tested in their own classes). */
    private static final Set<String> IMPLEMENTED = Set.of("smss-loan-math#02", "smss-loan-math#03", "smss-loan-math#04",
            "smss-loan-math#05", "smss-loan-math#06", "smss-loan-math#07", "smss-loan-math#08", "smss-loan-math#09", "smss-loan-math#10");

    @Test
    void LM02_implementedEntryPointsReturnAResult() throws Throwable {
        for (Call c : calls().stream().filter(c -> IMPLEMENTED.contains(c.ticket())).toList()) {
            c.call().execute();
        }
    }

    @Test
    void LM01_unimplementedEntryPointsFailExplicitlyNamingTheDeliveringTicket() {
        for (Call c : calls().stream().filter(c -> !IMPLEMENTED.contains(c.ticket())).toList()) {
            NotYetImplementedException e = assertThrows(NotYetImplementedException.class, c.call(), c.section());
            assertEquals(c.ticket(), e.ticket(), c.section());
            assertTrue(e.capability().startsWith(c.section() + " "), e.capability());
            assertTrue(e.getMessage().contains(LoanMathInfo.version()), e.getMessage());
            assertTrue(e.getMessage().contains(c.ticket()), e.getMessage());
        }
    }

    @Test
    void LM01_requestListsAreDefensiveCopies() {
        List<InstalmentDue> due = new ArrayList<>(List.of(new InstalmentDue(1, D, Amount.of(1))));
        DpdRequest req = new DpdRequest(D, due, TAU);
        due.clear();
        assertEquals(1, req.instalments().size());
        assertSame(TAU, req.unpaidTolerance());
    }
}
