package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.Stability;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.money.AnnualRate;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * §15.5 classification, provisioning and portfolio ratios: entry point. Used by loan-servicing (classification), finance (provisioning) and compliance-reporting (PAR).
 *
 * <p>Pure function of its inputs: no I/O, no clock, no hidden constants. Every regulatory or
 * [Default] value is a {@code RuleValue} in the request and is echoed in the result's
 * {@code parametersUsed()}.
 *
 * <p><b>Classification</b> ({@link #classify}):
 * <ul>
 *   <li>The class comes from the caller's DPD bands (general BR-LSV-006, housing BR-LSV-008), taken
 *       from the rule engine with rule key and version. The library holds no band.</li>
 *   <li>The bands must cover every DPD from 0 exactly once, ending in one open band (upper bound
 *       null); otherwise {@link LoanMathInputException#INVALID_PARAMETER}. For housing loans the
 *       treatment of DPD 0–90 is open item OI-03: the library assumes no class for that range, so a
 *       housing band set without it is rejected whatever the loan's DPD. An overlapping boundary
 *       (for example the day-180 overlap of reg. 45(3)–(4), LC-01) is likewise rejected.</li>
 *   <li><b>Month-end freeze</b> is loan-servicing's responsibility (FR-LSV-032): the library
 *       classifies for the as-of date it is given; the class loan-servicing computes at month-end is
 *       the frozen official class for provisioning and returns.</li>
 *   <li><b>Restructured loans</b> (FR-LSV-042): when the caller passes the class held at
 *       restructure, the class does not improve below it; a worse DPD class still applies. The
 *       caller decides when the hold ends (3 consecutive on-time instalments [Default], OI-08) and
 *       then passes null.</li>
 * </ul>
 */
@Api(stability = Stability.STABLE, since = "0.1.0", ticket = "smss-loan-math#05")
public final class PortfolioQuality {

    private PortfolioQuality() {
    }

    /**
     * Class of one loan from its DPD and the caller's bands.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} if the bands are
     *         missing or do not cover every DPD from 0 exactly once (housing: the OI-03 0–90 treatment
     *         must be supplied); {@link LoanMathInputException#INVALID_TERMS} for a missing as-of date
     *         or a negative DPD
     */
    public static ClassificationResult classify(ClassificationRequest request) {
        RuleValue<List<ClassBand>> rule = request.bands();
        List<ClassBand> bands = validBands(rule);
        if (request.asOf() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS, "as-of date is required");
        }
        int dpd = request.daysPastDue();
        if (dpd < 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "days past due must not be negative, was " + dpd);
        }
        LoanClass byDpd = bands.get(bands.size() - 1).loanClass();
        for (ClassBand b : bands) {
            if (b.toDpd() != null && dpd <= b.toDpd()) {
                byDpd = b.loanClass();
                break;
            }
        }
        LoanClass held = request.restructuredHeldClass();
        boolean keepHeld = held != null && held.compareTo(byDpd) >= 0;
        return new ClassificationResult(request.loanId(), keepHeld ? held : byDpd, keepHeld, List.of(rule));
    }

    /** Bands sorted by lower bound, checked to cover 0..∞ exactly once. */
    private static List<ClassBand> validBands(RuleValue<List<ClassBand>> rule) {
        if (rule == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "class bands are required (rule engine value: BR-LSV-006 general, BR-LSV-008 housing)");
        }
        String from = " (rule " + rule.ruleKey() + " v" + rule.ruleVersion() + ")";
        List<ClassBand> bands = new ArrayList<>(rule.value());
        if (bands.isEmpty()) {
            throw invalidBands("no class bands" + from);
        }
        for (ClassBand b : bands) {
            if (b.loanClass() == null || (b.toDpd() != null && b.toDpd() < b.fromDpd())) {
                throw invalidBands("class band " + b + " has no class or an upper bound below its lower bound" + from);
            }
        }
        bands.sort(Comparator.comparingInt(ClassBand::fromDpd));
        long next = 0;
        for (ClassBand b : bands) {
            if (b.fromDpd() != next) {
                throw invalidBands(next == 0
                        ? "class bands do not cover DPD 0 to " + (b.fromDpd() - 1) + from + ". Housing loans:"
                                + " the class for DPD 0–90 is open item OI-03 and must be supplied by the caller;"
                                + " the library assumes none"
                        : "class bands must cover every DPD exactly once; "
                                + (b.fromDpd() > next ? "gap" : "overlap") + " at DPD " + b.fromDpd() + from);
            }
            next = b.toDpd() == null ? Long.MAX_VALUE : b.toDpd() + 1L;
        }
        if (next != Long.MAX_VALUE) {
            throw invalidBands("the highest class band must be open (no upper bound); DPD above "
                    + (next - 1) + " has no class" + from);
        }
        return bands;
    }

    private static LoanMathInputException invalidBands(String message) {
        return new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER, message);
    }

    /**
     * Required provision per loan and the MFI total (BR-LSV-007). Per loan: outstanding principal ×
     * the rate of its class, rounded half-up to whole shillings; the total is the sum of the rounded
     * per-loan provisions. Pass month-end frozen classes for the official provision.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} if the rates are
     *         missing, a class being provisioned has no rate, or a rate is outside 0..1 or has more than
     *         6 decimals; {@link LoanMathInputException#INVALID_TERMS} for a loan without a class or
     *         with a missing or negative outstanding principal
     */
    public static ProvisionResult provision(ProvisionRequest request) {
        RuleValue<Map<LoanClass, BigDecimal>> rule = request.provisionRates();
        if (rule == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "provision rates are required (rule engine value, BR-LSV-007)");
        }
        List<LoanProvision> provisions = new ArrayList<>();
        Amount total = Amount.zero();
        for (LoanExposure loan : request.loans()) {
            Amount principal = outstanding(loan.loanId(), loan.outstandingPrincipal());
            if (loan.loanClass() == null) {
                throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                        "loan " + loan.loanId() + " has no class");
            }
            BigDecimal rate = rate(rule, loan.loanClass());
            Amount required = Amount.postedFrom(principal.value().multiply(rate));
            provisions.add(new LoanProvision(loan.loanId(), loan.loanClass(), rate, required));
            total = total.plus(required);
        }
        return new ProvisionResult(provisions, total, List.of(rule));
    }

    private static BigDecimal rate(RuleValue<Map<LoanClass, BigDecimal>> rule, LoanClass loanClass) {
        BigDecimal rate = rule.value().get(loanClass);
        if (rate == null || rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0
                || rate.stripTrailingZeros().scale() > AnnualRate.SCALE) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "provision rate for " + loanClass + " must be a fraction from 0 to 1 with at most "
                            + AnnualRate.SCALE + " decimals, was " + rate
                            + " (rule " + rule.ruleKey() + " v" + rule.ruleVersion() + ")");
        }
        return rate;
    }

    private static Amount outstanding(String loanId, Amount principal) {
        if (principal == null || principal.value().signum() < 0) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                    "outstanding principal of loan " + loanId + " must be present and not negative, was " + principal);
        }
        return principal;
    }

    /**
     * Portfolio at risk: PAR(x) = outstanding principal of loans with DPD &gt; x ÷ total outstanding
     * principal, for every requested x (reported at 1, 30, 60 and 90, §15.5). A loan with DPD equal
     * to x is not at risk at x. The ratio is a decimal fraction rounded half-up to 6
     * decimals ({@link AnnualRate#SCALE}, the NUMERIC(9,6) rate precision). When the total outstanding principal is zero (no loans, or
     * only fully repaid ones) every ratio is 0, never a division error.
     *
     * @throws LoanMathInputException {@link LoanMathInputException#INVALID_PARAMETER} for no thresholds
     *         or a negative one; {@link LoanMathInputException#INVALID_TERMS} for a missing as-of date, a
     *         negative DPD or a missing or negative outstanding principal
     */
    public static ParResult portfolioAtRisk(ParRequest request) {
        if (request.thresholds().isEmpty() || request.thresholds().stream().anyMatch(x -> x < 0)) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_PARAMETER,
                    "PAR thresholds must be one or more DPD values >= 0, was " + request.thresholds());
        }
        if (request.asOf() == null) {
            throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS, "as-of date is required");
        }
        Amount total = Amount.zero();
        for (LoanAtRisk loan : request.loans()) {
            total = total.plus(outstanding(loan.loanId(), loan.outstandingPrincipal()));
            if (loan.daysPastDue() < 0) {
                throw new LoanMathInputException(LoanMathInputException.INVALID_TERMS,
                        "days past due of loan " + loan.loanId() + " must not be negative, was " + loan.daysPastDue());
            }
        }
        List<ParPoint> points = new ArrayList<>();
        for (int x : request.thresholds()) {
            Amount atRisk = Amount.zero();
            for (LoanAtRisk loan : request.loans()) {
                if (loan.daysPastDue() > x) {
                    atRisk = atRisk.plus(loan.outstandingPrincipal());
                }
            }
            BigDecimal ratio = total.value().signum() == 0
                    ? BigDecimal.ZERO.setScale(AnnualRate.SCALE)
                    : atRisk.value().divide(total.value(), AnnualRate.SCALE, RoundingMode.HALF_UP);
            points.add(new ParPoint(x, atRisk, ratio));
        }
        return new ParResult(total, points, List.of());
    }
}
