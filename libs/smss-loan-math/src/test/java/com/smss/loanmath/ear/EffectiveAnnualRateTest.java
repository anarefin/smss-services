package com.smss.loanmath.ear;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** smss-loan-math#07, SRS §15.6 effective annual rate for the KFS and agreement (reg. 39(2)(d)). */
class EffectiveAnnualRateTest {

    private static final RuleValue<String> IRR = RuleValue.of("kfs.ear_method", "2", "SRS-15.6-IRR");

    /** TV-SCH-01 instalments: 5 × 184,600 and a last instalment of 184,583. */
    private static List<CashFlow> tvSch01Instalments() {
        List<CashFlow> flows = new ArrayList<>();
        for (int k = 1; k <= 5; k++) {
            flows.add(new CashFlow(k, Amount.of(184600)));
        }
        flows.add(new CashFlow(6, Amount.of(184583)));
        return flows;
    }

    private static String percent(BigDecimal fraction, int decimals) {
        return fraction.movePointRight(2).setScale(decimals, RoundingMode.HALF_UP).toPlainString();
    }

    private static CashFlow flow(int period, long amount) {
        return new CashFlow(period, Amount.of(amount));
    }

    private static EarRequest request(long net, int m, CashFlow... flows) {
        return new EarRequest(Amount.of(net), List.of(flows), m, IRR);
    }

    private static void assertCode(String code, Runnable call) {
        LoanMathInputException e = assertThrows(LoanMathInputException.class, call::run);
        assertEquals(code, e.code(), e.getMessage());
    }

    @Test
    void TV_EAR_01_tvSch01WithA2PercentFeeDeductedAtPayout() {
        // Given TV-SCH-01 with a 2 % processing fee (TZS 20,000) deducted at payout
        EarResult r = EffectiveAnnualRate.compute(
                new EarRequest(Amount.of(980000), tvSch01Instalments(), 12, IRR));
        // Then monthly i = 3.6129 %, nominal = 43.35 %, EAR = 53.10 %
        assertEquals("3.6129", percent(r.periodicRate(), 4));
        assertEquals("43.35", percent(r.nominalAnnualRate(), 2));
        assertEquals("53.10", percent(r.effectiveAnnualRate(), 2));
        assertEquals(List.of(IRR), r.parametersUsed());
    }

    @Test
    void TV_EAR_01_ratesAreReturnedAt6DecimalsAndNominalAndEarDeriveFromTheReturnedRate() {
        // Rate convention (§15 preamble, NUMERIC(9,6)): i half-up to 6 decimals = 0.036129; nominal = i × 12
        // = 0.433548; EAR = 1.036129^12 − 1 = 0.5309674… -> 0.530967.
        EarResult r = EffectiveAnnualRate.compute(new EarRequest(Amount.of(980000), tvSch01Instalments(), 12, IRR));
        assertEquals(new BigDecimal("0.036129"), r.periodicRate());
        assertEquals(new BigDecimal("0.433548"), r.nominalAnnualRate());
        assertEquals(new BigDecimal("0.530967"), r.effectiveAnnualRate());
    }

    // AC 1: formulas ---------------------------------------------------------------------------------

    @Test
    void LM07_15_6_solvesThePeriodicRateAndDerivesEarAndNominal() {
        // Given P_net 1,000 and one cash flow of 1,100 after one period, m = 12
        EarResult r = EffectiveAnnualRate.compute(request(1000, 12, flow(1, 1100)));
        // Then i = 10 %, nominal = i × 12 = 120 %, EAR = 1.1^12 − 1 = 213.8428376721 % -> 2.138428 (6 dp)
        assertEquals(new BigDecimal("0.100000"), r.periodicRate());
        assertEquals(new BigDecimal("1.200000"), r.nominalAnnualRate());
        assertEquals(new BigDecimal("2.138428"), r.effectiveAnnualRate());
    }

    @Test
    void LM07_15_6_ratesAbove100PercentPerPeriodAreBracketed() {
        // P_net 1,000 against 3,000 after one period: i = 200 %
        EarResult r = EffectiveAnnualRate.compute(request(1000, 1, flow(1, 3000)));
        assertEquals(new BigDecimal("2.000000"), r.periodicRate());
        assertEquals(new BigDecimal("2.000000"), r.effectiveAnnualRate());
    }

    @Test
    void LM07_15_6_cashFlowsEqualToNetAmountGiveAZeroRate() {
        EarResult r = EffectiveAnnualRate.compute(request(1200, 12, flow(1, 600), flow(2, 600)));
        assertEquals(0, r.periodicRate().signum());
        assertEquals(0, r.nominalAnnualRate().signum());
        assertEquals(0, r.effectiveAnnualRate().signum());
        assertEquals(0, r.iterations());
    }

    // AC 2: every mandatory fee and premium ---------------------------------------------------------

    @Test
    void LM07_15_6_feeDeductedAtPayoutReducesNetAmountReceived() {
        // Given principal 1,000,000 and the 2 % processing fee of TV-EAR-01 deducted at payout
        EarRequest req = EarRequest.forLoan(Amount.of(1000000), List.of(Amount.of(20000)), tvSch01Instalments(), 12, IRR);
        // Then P_net is 980,000 and the result is TV-EAR-01
        assertEquals(Amount.of(980000), req.netAmountReceived());
        EarResult r = EffectiveAnnualRate.compute(req);
        assertEquals("3.6129", percent(r.periodicRate(), 4));
        assertEquals("53.10", percent(r.effectiveAnnualRate(), 2));
    }

    @Test
    void LM07_15_6_feesAndPremiumsDeductedAtPayoutAllCount() {
        // principal 1,000, fee 30 and premium 20 deducted: P_net 950, 1,100 after one period
        EarRequest req = EarRequest.forLoan(Amount.of(1000), List.of(Amount.of(30), Amount.of(20)),
                List.of(flow(1, 1100)), 12, IRR);
        assertEquals(Amount.of(950), req.netAmountReceived());
        // i = 1,100 / 950 − 1 = 0.157894736842… -> 0.157895 (6 dp, half-up)
        assertEquals(new BigDecimal("0.157895"), EffectiveAnnualRate.compute(req).periodicRate());
    }

    @Test
    void LM07_15_6_feeOrPremiumPaidWithAnInstalmentAddsToThatPeriodsCashFlow() {
        // instalment 1,100 plus a premium of 50 in the same period: CF_1 = 1,150, i = 15 %
        EarResult r = EffectiveAnnualRate.compute(request(1000, 12, flow(1, 1100), flow(1, 50)));
        assertEquals(new BigDecimal("0.150000"), r.periodicRate());
    }

    @Test
    void LM07_15_6_forLoanRejectsMissingPrincipalAndMissingOrNegativeCharges() {
        List<CashFlow> flows = List.of(flow(1, 1100));
        assertCode(LoanMathInputException.INVALID_TERMS, () -> EarRequest.forLoan(null, List.of(), flows, 12, IRR));
        assertCode(LoanMathInputException.INVALID_TERMS,
                () -> EarRequest.forLoan(Amount.of(1000), Arrays.asList((Amount) null), flows, 12, IRR));
        assertCode(LoanMathInputException.INVALID_TERMS,
                () -> EarRequest.forLoan(Amount.of(1000), List.of(Amount.of(-1)), flows, 12, IRR));
    }

    // AC 4: solver -----------------------------------------------------------------------------------

    @Test
    void LM07_15_6_solverIsDeterministicWithinTheDocumentedCap() {
        EarRequest req = new EarRequest(Amount.of(980000), tvSch01Instalments(), 12, IRR);
        EarResult a = EffectiveAnnualRate.compute(req);
        EarResult b = EffectiveAnnualRate.compute(req);
        assertEquals(a, b);
        assertTrue(a.iterations() > 0 && a.iterations() <= EffectiveAnnualRate.MAX_ITERATIONS, "iterations " + a.iterations());
        assertEquals(new BigDecimal("1E-12"), EffectiveAnnualRate.TOLERANCE);
        assertEquals(com.smss.loanmath.money.AnnualRate.SCALE, a.periodicRate().scale());
    }

    @Test
    void LM07_15_6_reachingTheIterationCapIsAStableError() {
        // bracketing needs two doublings for i = 200 %; a cap of 1 stops during bracketing
        assertCode(LoanMathInputException.NO_SOLUTION, () -> EffectiveAnnualRate.compute(request(1000, 1, flow(1, 3000)), 1));
        // i = 10 % brackets at once; a cap of 3 stops during bisection
        assertCode(LoanMathInputException.NO_SOLUTION, () -> EffectiveAnnualRate.compute(request(1000, 1, flow(1, 1100)), 3));
    }

    @Test
    void LM07_15_6_cashFlowsBelowNetAmountHaveNoSolution() {
        assertCode(LoanMathInputException.NO_SOLUTION,
                () -> EffectiveAnnualRate.compute(request(980000, 12, flow(1, 184600))));
    }

    static Stream<Arguments> invalidTerms() {
        return Stream.of(
                Arguments.of("missing net amount", new EarRequest(null, List.of(flow(1, 1100)), 12, IRR)),
                Arguments.of("zero net amount", request(0, 12, flow(1, 1100))),
                Arguments.of("negative net amount", request(-5, 12, flow(1, 1100))),
                Arguments.of("m = 0", request(1000, 0, flow(1, 1100))),
                Arguments.of("no cash flows", request(1000, 12)),
                Arguments.of("missing amount", request(1000, 12, new CashFlow(1, null))),
                Arguments.of("negative amount", request(1000, 12, flow(1, 1100), flow(2, -1))),
                Arguments.of("period 0", request(1000, 12, flow(0, 1100))),
                Arguments.of("period too large to discount", request(1, 12, flow(1_000_000_000, 2))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTerms")
    void LM07_15_6_unusableTermsAreRejectedWithAStableCode(String why, EarRequest req) {
        assertCode(LoanMathInputException.INVALID_TERMS, () -> EffectiveAnnualRate.compute(req));
    }

    // AC 5: method selectable by the caller (OI-16) --------------------------------------------------

    @Test
    void LM07_OI_16_methodComesFromTheRuleEngineAndIsEchoed() {
        RuleValue<String> v7 = RuleValue.of("kfs.ear_method", "7", EffectiveAnnualRate.SRS_15_6_IRR);
        EarResult r = EffectiveAnnualRate.compute(new EarRequest(Amount.of(1000), List.of(flow(1, 1100)), 12, v7));
        assertEquals(List.of(v7), r.parametersUsed());
    }

    @Test
    void LM07_OI_16_unknownOrMissingMethodIsRejectedWithAStableCode() {
        RuleValue<String> bot = RuleValue.of("kfs.ear_method", "8", "BOT-PRESCRIBED");
        assertCode(LoanMathInputException.INVALID_PARAMETER,
                () -> EffectiveAnnualRate.compute(new EarRequest(Amount.of(1000), List.of(flow(1, 1100)), 12, bot)));
        assertCode(LoanMathInputException.INVALID_PARAMETER,
                () -> EffectiveAnnualRate.compute(new EarRequest(Amount.of(1000), List.of(flow(1, 1100)), 12, null)));
    }
}
