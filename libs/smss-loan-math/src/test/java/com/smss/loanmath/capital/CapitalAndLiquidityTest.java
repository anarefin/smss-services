package com.smss.loanmath.capital;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** smss-loan-math#10, SRS §15.8 capital and liquidity (BR-FIN-002). */
class CapitalAndLiquidityTest {

    private static final RuleValue<Amount> MINIMUM = RuleValue.of("finance.minimum_core_capital", "3",
            Amount.of(20000000));

    private static LiquidityRequest liquidity(long cash, long bank, long segregated, long bills, long total) {
        return new LiquidityRequest(Amount.of(cash), Amount.of(bank), Amount.of(segregated), Amount.of(bills),
                Amount.of(total));
    }

    // Liquid assets ratio --------------------------------------------------------------------------

    @Test
    void LM10_15_8_liquidAssetsRatioIsCashPlusBankPlusEligibleBillsOverTotalAssets() {
        // (5,000,000 + 12,000,000 + 8,000,000) ÷ 100,000,000 = 0.25
        LiquidityResult r = CapitalAndLiquidity.liquidAssetsRatio(
                liquidity(5000000, 12000000, 0, 8000000, 100000000));

        assertEquals(Amount.of(25000000), r.liquidAssets());
        assertEquals(Amount.of(100000000), r.totalAssets());
        assertEquals(new BigDecimal("0.250000"), r.liquidAssetsRatio());
        assertEquals(List.of(), r.parametersUsed());
    }

    @Test
    void LM10_15_8_segregatedCollateralAccountIsNeverCounted() {
        LiquidityResult without = CapitalAndLiquidity.liquidAssetsRatio(
                liquidity(5000000, 12000000, 0, 8000000, 100000000));
        LiquidityResult with = CapitalAndLiquidity.liquidAssetsRatio(
                liquidity(5000000, 12000000, 30000000, 8000000, 100000000));

        assertEquals(without.liquidAssets(), with.liquidAssets());
        assertEquals(without.liquidAssetsRatio(), with.liquidAssetsRatio());
    }

    @Test
    void LM10_15_8_ratioIsHalfUpToSixDecimals() {
        // 1 ÷ 3 = 0.333333...; 2 ÷ 3 = 0.666666... → 0.666667
        assertEquals(new BigDecimal("0.333333"),
                CapitalAndLiquidity.liquidAssetsRatio(liquidity(1, 0, 0, 0, 3)).liquidAssetsRatio());
        assertEquals(new BigDecimal("0.666667"),
                CapitalAndLiquidity.liquidAssetsRatio(liquidity(1, 1, 0, 0, 3)).liquidAssetsRatio());
    }

    @Test
    void LM10_15_8_zeroTotalAssetsGivesARatioOfZeroNotADivisionError() {
        LiquidityResult r = CapitalAndLiquidity.liquidAssetsRatio(liquidity(0, 0, 0, 0, 0));

        assertEquals(Amount.zero(), r.liquidAssets());
        assertEquals(Amount.zero(), r.totalAssets());
        assertEquals(new BigDecimal("0.000000"), r.liquidAssetsRatio());
    }

    @Test
    void LM10_15_8_missingOrNegativeLiquidityInputIsRejected() {
        Amount one = Amount.of(1);
        Amount minus = Amount.of(-1);
        Amount total = Amount.of(100);
        List<LiquidityRequest> bad = List.of(
                new LiquidityRequest(null, one, one, one, total),
                new LiquidityRequest(one, null, one, one, total),
                new LiquidityRequest(one, one, null, one, total),
                new LiquidityRequest(one, one, one, null, total),
                new LiquidityRequest(one, one, one, one, null),
                new LiquidityRequest(minus, one, one, one, total),
                new LiquidityRequest(one, minus, one, one, total),
                new LiquidityRequest(one, one, minus, one, total),
                new LiquidityRequest(one, one, one, minus, total),
                new LiquidityRequest(one, one, one, one, minus));
        for (LiquidityRequest req : bad) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class,
                    () -> CapitalAndLiquidity.liquidAssetsRatio(req), String.valueOf(req));
            assertEquals(LoanMathInputException.INVALID_TERMS, e.code());
        }
    }

    @Test
    void LM10_15_8_liquidAssetsAndSegregatedAccountAboveTotalAssetsIsRejected() {
        // Total assets include every liquid asset and the segregated collateral account.
        LoanMathInputException e = assertThrows(LoanMathInputException.class,
                () -> CapitalAndLiquidity.liquidAssetsRatio(liquidity(40, 30, 31, 0, 100)));
        assertEquals(LoanMathInputException.INVALID_TERMS, e.code());
        LoanMathInputException zero = assertThrows(LoanMathInputException.class,
                () -> CapitalAndLiquidity.liquidAssetsRatio(liquidity(1, 0, 0, 0, 0)));
        assertEquals(LoanMathInputException.INVALID_TERMS, zero.code());
        // Exactly equal is a valid balance sheet: ratio 1 less the segregated share.
        assertEquals(new BigDecimal("0.690000"),
                CapitalAndLiquidity.liquidAssetsRatio(liquidity(40, 29, 31, 0, 100)).liquidAssetsRatio());
    }

    // Core capital ---------------------------------------------------------------------------------

    @Test
    void LM10_15_8_coreCapitalIsShareCapitalPlusGrantsPlusReservesPlusRetainedEarnings() {
        CoreCapitalResult r = CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(Amount.of(15000000),
                Amount.of(3000000), Amount.of(2500000), Amount.of(1200000), MINIMUM));

        assertEquals(Amount.of(21700000), r.coreCapital());
        assertEquals(Amount.of(20000000), r.minimumCapital());
        assertEquals(Amount.of(1700000), r.surplusOrShortfall());
        assertTrue(r.meetsMinimum());
        assertEquals(List.of(MINIMUM), r.parametersUsed());
    }

    @Test
    void LM10_15_8_currentYearLossReducesCoreCapitalAndAShortfallIsNegative() {
        CoreCapitalResult r = CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(Amount.of(15000000),
                Amount.of(3000000), Amount.of(2500000), Amount.of("-750000.50"), MINIMUM));

        assertEquals(Amount.of("19749999.50"), r.coreCapital());
        assertEquals(Amount.of("-250000.50"), r.surplusOrShortfall());
        assertFalse(r.meetsMinimum());
    }

    @Test
    void LM10_15_8_coreCapitalExactlyAtTheMinimumMeetsIt() {
        CoreCapitalResult r = CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(Amount.of(20000000),
                Amount.zero(), Amount.zero(), Amount.zero(), MINIMUM));

        assertEquals(Amount.zero(), r.surplusOrShortfall());
        assertTrue(r.meetsMinimum());
    }

    @Test
    void LM10_BR_FIN_002_minimumComesFromTheCallerSoAHigherBoTMinimumIsUsedAndEchoed() {
        RuleValue<Amount> higher = RuleValue.of("finance.minimum_core_capital", "7", Amount.of(50000000));
        CoreCapitalResult r = CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(Amount.of(15000000),
                Amount.of(3000000), Amount.of(2500000), Amount.of(1200000), higher));

        assertEquals(Amount.of(50000000), r.minimumCapital());
        assertEquals(Amount.of(-28300000), r.surplusOrShortfall());
        assertFalse(r.meetsMinimum());
        assertEquals(List.of(higher), r.parametersUsed());
    }

    @Test
    void LM10_15_8_missingOrNegativeCapitalComponentIsRejected() {
        Amount one = Amount.of(1);
        Amount minus = Amount.of(-1);
        List<CoreCapitalRequest> bad = List.of(
                new CoreCapitalRequest(null, one, one, one, MINIMUM),
                new CoreCapitalRequest(one, null, one, one, MINIMUM),
                new CoreCapitalRequest(one, one, null, one, MINIMUM),
                new CoreCapitalRequest(one, one, one, null, MINIMUM),
                new CoreCapitalRequest(minus, one, one, one, MINIMUM),
                new CoreCapitalRequest(one, minus, one, one, MINIMUM),
                new CoreCapitalRequest(one, one, minus, one, MINIMUM));
        for (CoreCapitalRequest req : bad) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class,
                    () -> CapitalAndLiquidity.coreCapital(req), String.valueOf(req));
            assertEquals(LoanMathInputException.INVALID_TERMS, e.code());
        }
    }

    @Test
    void LM10_BR_FIN_002_missingOrNegativeMinimumIsAnInvalidParameter() {
        Amount one = Amount.of(1);
        LoanMathInputException missing = assertThrows(LoanMathInputException.class,
                () -> CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(one, one, one, one, null)));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, missing.code());
        LoanMathInputException negative = assertThrows(LoanMathInputException.class,
                () -> CapitalAndLiquidity.coreCapital(new CoreCapitalRequest(one, one, one, one,
                        RuleValue.of("finance.minimum_core_capital", "1", Amount.of(-1)))));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, negative.code());
    }
}
