package com.smss.loanmath.ear;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;

/**
 * §15.6 effective annual rate: entry point. Used by customer-origination for the KFS and agreement (reg. 39(2)(d)).
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 *
 * <p>Method {@value #SRS_15_6_IRR} (the SRS formula): solve
 * P_net = Σ CF_k ÷ (1 + i)^t_k for the periodic internal rate i; EAR = (1 + i)^m − 1; nominal
 * annual equivalent = i × m.
 * <ul>
 *   <li><b>What goes in.</b> Every mandatory fee and premium counts: one deducted at payout reduces
 *       P_net ({@link EarRequest#forLoan}); one paid with an instalment is a cash flow of that period.
 *       Several cash flows may share a period (instalment, fee, premium); they add up.</li>
 *   <li><b>Method selection (OI-16).</b> The formula is chosen by the caller-supplied method
 *       identifier ({@link EarRequest#method()}, a rule-engine value). If BoT prescribes a standard
 *       formula, a later MINOR adds its identifier and the rule engine switches to it; callers do
 *       not change. An unknown identifier is rejected with
 *       {@link LoanMathInputException#INVALID_PARAMETER}.</li>
 *   <li><b>Solver.</b> Exact decimal arithmetic in {@link MathContext#DECIMAL128} (34 significant
 *       digits), no binary floating point. Bracketing from [0, 1] (the upper bound doubles until it
 *       brackets the root), then bisection until the bracket is no wider than {@link #TOLERANCE}
 *       (10^−12 per period). Bracketing and bisection steps together are capped at
 *       {@link #MAX_ITERATIONS}; the same inputs always give the same result and iteration count.
 *       Rates are returned per the rate convention (§15 preamble, NUMERIC(9,6)): the periodic rate
 *       half-up to {@link AnnualRate#SCALE} (6) decimals; nominal (i × m, exact) and EAR (half-up to 6
 *       decimals) are derived from that returned rate so the three disclosed figures are consistent.</li>
 *   <li><b>No solution.</b> When the cash flows add up to less than P_net there is no non-negative
 *       rate; the call fails with {@link LoanMathInputException#NO_SOLUTION}, as it does if the
 *       iteration cap is reached. Cash flows exactly equal to P_net give i = 0.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#07")
public final class EffectiveAnnualRate {

    /** Method identifier of the SRS §15.6 internal-rate formula. Since 0.6.0. */
    public static final String SRS_15_6_IRR = "SRS-15.6-IRR";

    /** Solver tolerance: the final bracket on the periodic rate is no wider than this. Since 0.6.0. */
    public static final BigDecimal TOLERANCE = new BigDecimal("1E-12");

    /** Solver cap on bracketing plus bisection steps. Since 0.6.0. */
    public static final int MAX_ITERATIONS = 200;

    private static final MathContext MC = MathContext.DECIMAL128;

    private EffectiveAnnualRate() {
    }

    /**
     * Solves for the periodic internal rate and returns EAR and the nominal equivalent.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} for a missing or
     *         unknown method; {@link LoanMathInputException#INVALID_TERMS} for a non-positive P_net,
     *         m &lt; 1, no cash flows, a cash flow with a missing or negative amount or a period &lt; 1,
     *         or a period too large to discount; {@link LoanMathInputException#NO_SOLUTION} when the
     *         cash flows add up to less than P_net or the solver reaches {@link #MAX_ITERATIONS}
     */
    public static EarResult compute(EarRequest request) {
        return compute(request, MAX_ITERATIONS);
    }

    /** Package-private so the iteration-cap path can be tested with a smaller cap. */
    static EarResult compute(EarRequest request, int maxIterations) {
        method(request.method());
        BigDecimal pNet = validate(request);
        BigDecimal total = BigDecimal.ZERO;
        for (CashFlow f : request.cashFlows()) {
            total = total.add(f.amount().value());
        }
        int cmp = total.compareTo(pNet);
        if (cmp < 0) {
            throw new LoanMathInputException(LoanMathInputException.NO_SOLUTION,
                    "cash flows " + total.toPlainString() + " add up to less than the net amount received "
                            + pNet.toPlainString() + ": no non-negative internal rate");
        }
        List<RuleValue<?>> used = List.of(request.method());
        if (cmp == 0) {
            return result(BigDecimal.ZERO, request.periodsPerYear(), 0, used);
        }
        try {
            BigDecimal lo = BigDecimal.ZERO;
            BigDecimal hi = BigDecimal.ONE;
            int iterations = 0;
            while (presentValue(request.cashFlows(), hi).compareTo(pNet) > 0) {
                iterations = step(iterations, maxIterations);
                lo = hi;
                hi = hi.multiply(BigDecimal.TWO);
            }
            while (hi.subtract(lo).compareTo(TOLERANCE) > 0) {
                iterations = step(iterations, maxIterations);
                BigDecimal mid = lo.add(hi).divide(BigDecimal.TWO, MC);
                if (presentValue(request.cashFlows(), mid).compareTo(pNet) > 0) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            return result(lo.add(hi).divide(BigDecimal.TWO, MC), request.periodsPerYear(), iterations, used);
        } catch (ArithmeticException e) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "cash-flow periods too large to discount: " + e.getMessage());
        }
    }

    private static int step(int iterations, int maxIterations) {
        if (iterations >= maxIterations) {
            throw new LoanMathInputException(LoanMathInputException.NO_SOLUTION,
                    "EAR solver did not converge within " + maxIterations + " iterations");
        }
        return iterations + 1;
    }

    private static BigDecimal presentValue(List<CashFlow> flows, BigDecimal i) {
        BigDecimal onePlusI = BigDecimal.ONE.add(i);
        BigDecimal pv = BigDecimal.ZERO;
        for (CashFlow f : flows) {
            pv = pv.add(f.amount().value().divide(onePlusI.pow(f.period(), MC), MC), MC);
        }
        return pv;
    }

    private static EarResult result(BigDecimal i, int m, int iterations, List<RuleValue<?>> used) {
        int scale = AnnualRate.SCALE;
        BigDecimal periodic = i.setScale(scale, RoundingMode.HALF_UP);
        // Nominal and EAR derive from the returned (rounded) periodic rate, so the three disclosed
        // figures agree with each other exactly: nominal = i × m, EAR = (1 + i)^m − 1.
        BigDecimal nominal = periodic.multiply(BigDecimal.valueOf(m));
        BigDecimal ear = BigDecimal.ONE.add(periodic).pow(m, MC).subtract(BigDecimal.ONE).setScale(scale, RoundingMode.HALF_UP);
        return new EarResult(periodic, nominal, ear, iterations, used);
    }

    private static void method(RuleValue<String> method) {
        if (method == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "EAR method is required (rule engine value, OI-16), for example " + SRS_15_6_IRR);
        }
        if (!SRS_15_6_IRR.equals(method.value())) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "unknown EAR method " + method.value() + " from rule " + method.ruleKey() + " v"
                            + method.ruleVersion() + "; supported: " + SRS_15_6_IRR);
        }
    }

    private static BigDecimal validate(EarRequest request) {
        if (request.netAmountReceived() == null || request.netAmountReceived().value().signum() <= 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "net amount received must be positive, was " + request.netAmountReceived());
        }
        if (request.periodsPerYear() < 1) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "periods per year must be at least 1, was " + request.periodsPerYear());
        }
        if (request.cashFlows().isEmpty()) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS, "at least one cash flow is required");
        }
        for (CashFlow f : request.cashFlows()) {
            if (f.amount() == null || f.amount().value().signum() < 0 || f.period() < 1) {
                throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                        "every cash flow needs a period of at least 1 and a non-negative amount, was " + f);
            }
        }
        return request.netAmountReceived().value();
    }
}
