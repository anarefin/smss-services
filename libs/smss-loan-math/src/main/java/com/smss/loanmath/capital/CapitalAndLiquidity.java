package com.smss.loanmath.capital;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * §15.8 capital and liquidity: entry point. Used by finance and compliance-reporting.
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 *
 * <ul>
 *   <li>Liquid assets ratio = (cash + bank balances excl. the segregated collateral account + eligible
 *       T-bills and bonds) ÷ total assets, a decimal fraction half-up to 6 decimals
 *       ({@link AnnualRate#SCALE}). The segregated collateral account is a separate input and is never
 *       counted. Total assets of zero (only possible when every asset is zero) give a ratio of 0.</li>
 *   <li>Core capital = paid-up share capital + capital grants + reserves + retained earnings (incl.
 *       current-year profit or loss, which may be negative), compared with the minimum core capital
 *       (BR-FIN-002) the caller takes from the rule engine. No amount is rounded: the sums are exact.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#10")
public final class CapitalAndLiquidity {

    private CapitalAndLiquidity() {
    }

    /**
     * Liquid assets ratio.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for a missing or negative
     *         amount, or when liquid assets plus the segregated collateral account exceed total assets
     */
    public static LiquidityResult liquidAssetsRatio(LiquidityRequest request) {
        for (Amount a : new Amount[] {request.cash(), request.bankBalances(), request.segregatedCollateralAccount(),
                request.eligibleTreasuryBillsAndBonds(), request.totalAssets()}) {
            requireNonNegative(a, "cash, bank balances, segregated collateral account, eligible T-bills and bonds"
                    + " and total assets must be non-negative amounts");
        }
        Amount liquid = request.cash().plus(request.bankBalances()).plus(request.eligibleTreasuryBillsAndBonds());
        Amount total = request.totalAssets();
        if (liquid.plus(request.segregatedCollateralAccount()).compareTo(total) > 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "liquid assets " + liquid + " plus segregated collateral account "
                            + request.segregatedCollateralAccount() + " exceed total assets " + total);
        }
        BigDecimal ratio = total.value().signum() == 0
                ? BigDecimal.ZERO.setScale(AnnualRate.SCALE)
                : liquid.value().divide(total.value(), AnnualRate.SCALE, RoundingMode.HALF_UP);
        return new LiquidityResult(liquid, total, ratio, List.of());
    }

    /**
     * Core capital compared with the minimum.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_TERMS} for a missing component or a
     *         negative share capital, capital grant or reserve (retained earnings may be negative);
     *         {@link LoanMathInputException#INVALID_PARAMETER} for a missing or negative minimum
     */
    public static CoreCapitalResult coreCapital(CoreCapitalRequest request) {
        String message = "paid-up share capital, capital grants and reserves must be non-negative amounts";
        requireNonNegative(request.paidUpShareCapital(), message);
        requireNonNegative(request.capitalGrants(), message);
        requireNonNegative(request.reserves(), message);
        if (request.retainedEarnings() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "retained earnings (incl. current-year profit or loss) are required");
        }
        if (request.minimumCapital() == null || request.minimumCapital().value().value().signum() < 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "minimum core capital (BR-FIN-002) must be a non-negative rule value from the rule engine");
        }
        Amount minimum = request.minimumCapital().value();
        Amount core = request.paidUpShareCapital().plus(request.capitalGrants()).plus(request.reserves())
                .plus(request.retainedEarnings());
        Amount surplus = core.minus(minimum);
        return new CoreCapitalResult(core, minimum, surplus, surplus.value().signum() >= 0,
                List.of(request.minimumCapital()));
    }

    private static void requireNonNegative(Amount a, String message) {
        if (a == null || a.value().signum() < 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS, message);
        }
    }
}
