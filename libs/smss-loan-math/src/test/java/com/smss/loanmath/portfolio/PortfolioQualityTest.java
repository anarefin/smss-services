package com.smss.loanmath.portfolio;

import static com.smss.loanmath.portfolio.LoanClass.CURRENT;
import static com.smss.loanmath.portfolio.LoanClass.DOUBTFUL;
import static com.smss.loanmath.portfolio.LoanClass.ESPECIALLY_MENTIONED;
import static com.smss.loanmath.portfolio.LoanClass.LOSS;
import static com.smss.loanmath.portfolio.LoanClass.SUBSTANDARD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** smss-loan-math#05, SRS §15.5 classification, provisioning and portfolio at risk. */
class PortfolioQualityTest {

    private static final LocalDate MONTH_END = LocalDate.of(2027, 3, 31);

    /** BR-LSV-006 as the rule engine would return it (test data, not a library constant). */
    static final RuleValue<List<ClassBand>> GENERAL = RuleValue.of("loan.classification.general", "1", List.of(
            new ClassBand(CURRENT, 0, 5),
            new ClassBand(ESPECIALLY_MENTIONED, 6, 30),
            new ClassBand(SUBSTANDARD, 31, 60),
            new ClassBand(DOUBTFUL, 61, 90),
            new ClassBand(LOSS, 91, null)));

    private static ClassificationResult classify(int dpd, RuleValue<List<ClassBand>> bands, LoanClass held) {
        return PortfolioQuality.classify(new ClassificationRequest("L-1", MONTH_END, dpd, bands, held));
    }

    @ParameterizedTest
    @CsvSource({"0,CURRENT", "5,CURRENT", "6,ESPECIALLY_MENTIONED", "30,ESPECIALLY_MENTIONED",
            "31,SUBSTANDARD", "60,SUBSTANDARD", "61,DOUBTFUL", "90,DOUBTFUL", "91,LOSS", "4000,LOSS"})
    void LM05_BR_LSV_006_generalClassFromDpdUsesCallerBands(int dpd, LoanClass expected) {
        ClassificationResult r = classify(dpd, GENERAL, null);
        assertEquals("L-1", r.loanId());
        assertEquals(expected, r.loanClass());
        assertFalse(r.heldForRestructure());
        assertEquals(List.of(GENERAL), r.parametersUsed());
    }

    /** BR-LSV-008 bands from DPD 91, as the rule engine would return them. */
    private static List<ClassBand> housingFrom91() {
        return List.of(
                new ClassBand(SUBSTANDARD, 91, 180),
                new ClassBand(DOUBTFUL, 181, 360),
                new ClassBand(LOSS, 361, null));
    }

    /**
     * Housing bands with the 0–90 treatment supplied by the caller. OI-03 is open: the 0–90 bands here
     * are test data (the OI-03 proposed default, general schedule), not something the library assumes.
     */
    static final RuleValue<List<ClassBand>> HOUSING = RuleValue.of("loan.classification.housing", "1", concat(
            List.of(new ClassBand(CURRENT, 0, 5),
                    new ClassBand(ESPECIALLY_MENTIONED, 6, 30),
                    new ClassBand(SUBSTANDARD, 31, 60),
                    new ClassBand(DOUBTFUL, 61, 90)),
            housingFrom91()));

    private static List<ClassBand> concat(List<ClassBand> a, List<ClassBand> b) {
        List<ClassBand> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }

    @ParameterizedTest
    @CsvSource({"90,DOUBTFUL", "91,SUBSTANDARD", "180,SUBSTANDARD", "181,DOUBTFUL", "360,DOUBTFUL", "361,LOSS"})
    void LM05_BR_LSV_008_housingClassFromDpdUsesCallerBands(int dpd, LoanClass expected) {
        ClassificationResult r = classify(dpd, HOUSING, null);
        assertEquals(expected, r.loanClass());
        assertEquals(List.of(HOUSING), r.parametersUsed());
    }

    @ParameterizedTest
    @CsvSource({"0", "45", "90", "120", "400"})
    void LM05_OI_03_housingWithoutTheCallerSupplied0To90TreatmentFailsClearlyWhateverTheDpd(int dpd) {
        RuleValue<List<ClassBand>> noOi03 = RuleValue.of("loan.classification.housing", "1", housingFrom91());
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> classify(dpd, noOi03, null));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
        assertTrue(e.getMessage().contains("DPD 0"), e.getMessage());
        assertTrue(e.getMessage().contains("OI-03"), e.getMessage());
        assertTrue(e.getMessage().contains("loan.classification.housing"), e.getMessage());
    }

    @Test
    void LM05_bandsAreRequired() {
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> classify(3, null, null));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
    }

    static List<List<ClassBand>> invalidBandSets() {
        return List.of(
                List.of(),
                // gap 31..
                List.of(new ClassBand(CURRENT, 0, 30), new ClassBand(LOSS, 32, null)),
                // overlap at 180 (the LC-01 day-180 overlap must be resolved by the caller)
                List.of(new ClassBand(CURRENT, 0, 180), new ClassBand(LOSS, 180, null)),
                // no open upper band
                List.of(new ClassBand(CURRENT, 0, 30), new ClassBand(LOSS, 31, 9999)),
                // open band not last
                List.of(new ClassBand(CURRENT, 0, null), new ClassBand(LOSS, 31, null)),
                // inverted band
                List.of(new ClassBand(CURRENT, 0, 10), new ClassBand(DOUBTFUL, 11, 5), new ClassBand(LOSS, 6, null)),
                // missing class
                List.of(new ClassBand(null, 0, null)));
    }

    @Test
    void LM05_bandsMustCoverEveryDpdFromZeroExactlyOnce() {
        for (List<ClassBand> bands : invalidBandSets()) {
            RuleValue<List<ClassBand>> rule = RuleValue.of("loan.classification.general", "9", bands);
            LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> classify(3, rule, null),
                    bands.toString());
            assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
            assertTrue(e.getMessage().contains("loan.classification.general v9"), e.getMessage());
        }
    }

    @Test
    void LM05_bandsMayArriveInAnyOrder() {
        RuleValue<List<ClassBand>> shuffled = RuleValue.of("loan.classification.general", "1", List.of(
                new ClassBand(LOSS, 91, null), new ClassBand(CURRENT, 0, 5), new ClassBand(DOUBTFUL, 61, 90),
                new ClassBand(SUBSTANDARD, 31, 60), new ClassBand(ESPECIALLY_MENTIONED, 6, 30)));
        assertEquals(DOUBTFUL, classify(61, shuffled, null).loanClass());
    }

    @Test
    void LM05_invalidLoanInputsAreRejected() {
        LoanMathInputException neg = assertThrows(LoanMathInputException.class, () -> classify(-1, GENERAL, null));
        assertEquals(LoanMathInputException.INVALID_TERMS, neg.code());
        LoanMathInputException noAsOf = assertThrows(LoanMathInputException.class,
                () -> PortfolioQuality.classify(new ClassificationRequest("L-1", null, 3, GENERAL, null)));
        assertEquals(LoanMathInputException.INVALID_TERMS, noAsOf.code());
    }

    @Test
    void LM05_FR_LSV_042_restructuredLoanKeepsItsHeldClassWhenDpdWouldImproveIt() {
        // Given a restructured loan held at Doubtful, now 0 DPD (Current by DPD)
        ClassificationResult r = classify(0, GENERAL, DOUBTFUL);
        // Then it keeps Doubtful
        assertEquals(DOUBTFUL, r.loanClass());
        assertTrue(r.heldForRestructure());
    }

    @Test
    void LM05_FR_LSV_042_restructuredLoanStillWorsensWithDpd() {
        // "does not improve at once": a worse DPD class still applies
        ClassificationResult r = classify(91, GENERAL, SUBSTANDARD);
        assertEquals(LOSS, r.loanClass());
        assertFalse(r.heldForRestructure());
    }

    @Test
    void LM05_FR_LSV_042_heldClassEqualToDpdClassIsReportedAsHeld() {
        ClassificationResult r = classify(45, GENERAL, SUBSTANDARD);
        assertEquals(SUBSTANDARD, r.loanClass());
        assertTrue(r.heldForRestructure());
    }

    // Provisioning (BR-LSV-007) ---------------------------------------------------------------------

    /** BR-LSV-007 rates as the rule engine would return them (test data, not a library constant). */
    static final RuleValue<Map<LoanClass, BigDecimal>> RATES = RuleValue.of("loan.provision.rates.general", "2", rates(
            "0.01", "0.05", "0.25", "0.50", "1.00"));

    private static Map<LoanClass, BigDecimal> rates(String... r) {
        Map<LoanClass, BigDecimal> m = new EnumMap<>(LoanClass.class);
        for (int i = 0; i < r.length; i++) {
            m.put(LoanClass.values()[i], new BigDecimal(r[i]));
        }
        return m;
    }

    private static LoanExposure exposure(String id, String principal, LoanClass c) {
        return new LoanExposure(id, Amount.of(principal), c);
    }

    @Test
    void LM05_BR_LSV_007_requiredProvisionIsOutstandingPrincipalTimesClassRateAndTheTotalIsTheSum() {
        // Given one loan per class, with products that need half-up rounding to whole shillings
        ProvisionResult r = PortfolioQuality.provision(new ProvisionRequest(List.of(
                exposure("A", "1000000.00", CURRENT),             // 10,000.00
                exposure("B", "184550.00", ESPECIALLY_MENTIONED), // 9,227.50 -> 9,228
                exposure("C", "333333.00", SUBSTANDARD),          // 83,333.25 -> 83,333
                exposure("D", "100001.00", DOUBTFUL),             // 50,000.50 -> 50,001
                exposure("E", "12345.67", LOSS)), RATES));        // 12,345.67 -> 12,346
        assertEquals(List.of(
                new LoanProvision("A", CURRENT, new BigDecimal("0.01"), Amount.of(10_000)),
                new LoanProvision("B", ESPECIALLY_MENTIONED, new BigDecimal("0.05"), Amount.of(9_228)),
                new LoanProvision("C", SUBSTANDARD, new BigDecimal("0.25"), Amount.of(83_333)),
                new LoanProvision("D", DOUBTFUL, new BigDecimal("0.50"), Amount.of(50_001)),
                new LoanProvision("E", LOSS, new BigDecimal("1.00"), Amount.of(12_346))), r.loans());
        assertEquals(Amount.of(164_908), r.total());
        assertEquals(List.of(RATES), r.parametersUsed());
    }

    @Test
    void LM05_BR_LSV_007_noLoansGivesAZeroTotal() {
        ProvisionResult r = PortfolioQuality.provision(new ProvisionRequest(List.of(), RATES));
        assertEquals(Amount.zero(), r.total());
        assertTrue(r.loans().isEmpty());
    }

    @Test
    void LM05_BR_LSV_007_ratesAreRequiredForEveryClassProvisionedAndMustBeFractionsWithAtMost6Decimals() {
        List<LoanExposure> loss = List.of(exposure("E", "100.00", LOSS));
        List<RuleValue<Map<LoanClass, BigDecimal>>> bad = List.of(
                RuleValue.of("loan.provision.rates.general", "7", rates("0.01", "0.05", "0.25", "0.50")),
                RuleValue.of("loan.provision.rates.general", "7", rates("0.01", "0.05", "0.25", "0.50", "1.01")),
                RuleValue.of("loan.provision.rates.general", "7", rates("0.01", "0.05", "0.25", "0.50", "-0.01")),
                RuleValue.of("loan.provision.rates.general", "7", rates("0.01", "0.05", "0.25", "0.50", "0.9999999")));
        for (RuleValue<Map<LoanClass, BigDecimal>> rule : bad) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class,
                    () -> PortfolioQuality.provision(new ProvisionRequest(loss, rule)), rule.toString());
            assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
            assertTrue(e.getMessage().contains("loan.provision.rates.general v7"), e.getMessage());
        }
        LoanMathInputException none = assertThrows(LoanMathInputException.class,
                () -> PortfolioQuality.provision(new ProvisionRequest(loss, null)));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, none.code());
        // a class not provisioned needs no rate
        assertEquals(Amount.of(1), PortfolioQuality.provision(new ProvisionRequest(
                List.of(exposure("A", "100.00", CURRENT)),
                RuleValue.of("loan.provision.rates.general", "7", rates("0.01")))).total());
    }

    @Test
    void LM05_BR_LSV_007_invalidLoansAreRejected() {
        for (LoanExposure bad : List.of(
                new LoanExposure("X", null, LOSS),
                new LoanExposure("X", Amount.of("-1.00"), LOSS),
                new LoanExposure("X", Amount.of(1), null))) {
            LoanMathInputException e = assertThrows(LoanMathInputException.class,
                    () -> PortfolioQuality.provision(new ProvisionRequest(List.of(bad), RATES)), bad.toString());
            assertEquals(LoanMathInputException.INVALID_TERMS, e.code());
        }
    }

    // Portfolio at risk PAR(x) ----------------------------------------------------------------------

    private static final List<Integer> PAR_POINTS = List.of(1, 30, 60, 90);

    private static LoanAtRisk atRisk(String id, long principal, int dpd) {
        return new LoanAtRisk(id, Amount.of(principal), dpd);
    }

    @Test
    void LM05_15_5_parIsPrincipalOfLoansWithDpdAboveXOverTotalPrincipalAt1_30_60_90() {
        // Given loans on both sides of every threshold (DPD > x, so DPD = x is not at risk)
        ParResult r = PortfolioQuality.portfolioAtRisk(new ParRequest(MONTH_END, List.of(
                atRisk("a", 100_000, 0), atRisk("b", 200_000, 1), atRisk("c", 300_000, 2),
                atRisk("d", 400_000, 30), atRisk("e", 500_000, 31), atRisk("f", 600_000, 60),
                atRisk("g", 700_000, 61), atRisk("h", 800_000, 90), atRisk("i", 900_000, 91)), PAR_POINTS));
        assertEquals(Amount.of(4_500_000), r.totalOutstandingPrincipal());
        assertEquals(List.of(
                new ParPoint(1, Amount.of(4_200_000), new BigDecimal("0.933333")),
                new ParPoint(30, Amount.of(3_500_000), new BigDecimal("0.777778")),
                new ParPoint(60, Amount.of(2_400_000), new BigDecimal("0.533333")),
                new ParPoint(90, Amount.of(900_000), new BigDecimal("0.200000"))), r.points());
        assertTrue(r.parametersUsed().isEmpty());
    }

    @Test
    void LM05_15_5_zeroTotalOutstandingGivesARatioOfZeroNotADivisionError() {
        for (List<LoanAtRisk> loans : List.of(List.<LoanAtRisk>of(), List.of(atRisk("a", 0, 120)))) {
            ParResult r = PortfolioQuality.portfolioAtRisk(new ParRequest(MONTH_END, loans, PAR_POINTS));
            assertEquals(Amount.zero(), r.totalOutstandingPrincipal());
            for (ParPoint p : r.points()) {
                assertEquals(Amount.zero(), p.atRiskPrincipal());
                assertEquals(new BigDecimal("0.000000"), p.ratio());
            }
            assertEquals(4, r.points().size());
        }
    }

    @Test
    void LM05_15_5_invalidParInputsAreRejected() {
        List<LoanAtRisk> ok = List.of(atRisk("a", 1, 0));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, assertThrows(LoanMathInputException.class,
                () -> PortfolioQuality.portfolioAtRisk(new ParRequest(MONTH_END, ok, List.of()))).code());
        assertEquals(LoanMathInputException.INVALID_PARAMETER, assertThrows(LoanMathInputException.class,
                () -> PortfolioQuality.portfolioAtRisk(new ParRequest(MONTH_END, ok, List.of(-1)))).code());
        assertEquals(LoanMathInputException.INVALID_TERMS, assertThrows(LoanMathInputException.class,
                () -> PortfolioQuality.portfolioAtRisk(new ParRequest(null, ok, PAR_POINTS))).code());
        for (LoanAtRisk bad : List.of(new LoanAtRisk("x", null, 0), new LoanAtRisk("x", Amount.of(-1), 0),
                new LoanAtRisk("x", Amount.of(1), -1))) {
            assertEquals(LoanMathInputException.INVALID_TERMS, assertThrows(LoanMathInputException.class,
                    () -> PortfolioQuality.portfolioAtRisk(new ParRequest(MONTH_END, List.of(bad), PAR_POINTS))).code(),
                    bad.toString());
        }
    }
}
