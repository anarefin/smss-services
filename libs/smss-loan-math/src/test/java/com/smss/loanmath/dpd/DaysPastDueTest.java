package com.smss.loanmath.dpd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smss.loanmath.LoanMathInputException;
import com.smss.loanmath.money.Amount;
import com.smss.loanmath.param.RuleValue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** smss-loan-math#04, SRS §15.4 days past due with unpaid tolerance τ. */
class DaysPastDueTest {

    private static final LocalDate AS_OF = LocalDate.of(2027, 3, 20);
    private static final RuleValue<Amount> TAU_0 = RuleValue.of("loan.dpd.unpaid_tolerance", "3", Amount.zero());

    private static InstalmentDue due(int number, String dueDate, String unpaid) {
        return new InstalmentDue(number, LocalDate.parse(dueDate), Amount.of(unpaid));
    }

    @Test
    void LM04_15_4_dpdIsAsOfMinusDueDateOfTheOldestUnpaidInstalment() {
        // Given instalment 1 paid and instalment 2 (due 2027-03-10) unpaid, as of 2027-03-20
        DpdResult r = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(
                due(1, "2027-02-10", "0.00"),
                due(2, "2027-03-10", "184600.00"),
                due(3, "2027-04-10", "184600.00")), TAU_0));
        // Then DPD = 10 days, driven by instalment 2, and τ is echoed
        assertEquals(10, r.daysPastDue());
        assertEquals(2, r.oldestUnpaidInstalment());
        assertEquals(List.of(TAU_0), r.parametersUsed());
    }

    private static RuleValue<Amount> tau(String value) {
        return RuleValue.of("loan.dpd.unpaid_tolerance", "3", Amount.of(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "0.01", "500.00", "1000.00"})
    void LM04_15_4_tauIsAcceptedFromZeroUpToTzs1000(String value) {
        DpdResult r = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(due(1, "2027-03-10", "5000.00")), tau(value)));
        assertEquals(10, r.daysPastDue());
        assertEquals(List.of(tau(value)), r.parametersUsed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1000.01", "1001.00", "-0.01"})
    void LM04_15_4_tauAbove1000OrNegativeIsRejectedWithAStableCode(String value) {
        DpdRequest req = new DpdRequest(AS_OF, List.of(due(1, "2027-03-10", "5000.00")), tau(value));
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> DaysPastDue.compute(req));
        assertEquals(LoanMathInputException.INVALID_PARAMETER, e.code());
        assertTrue(e.getMessage().contains("loan.dpd.unpaid_tolerance"), e.getMessage());
    }

    @Test
    void LM04_15_4_missingTauIsRejected() {
        DpdRequest req = new DpdRequest(AS_OF, List.of(due(1, "2027-03-10", "5000.00")), null);
        assertEquals(LoanMathInputException.INVALID_PARAMETER,
                assertThrows(LoanMathInputException.class, () -> DaysPastDue.compute(req)).code());
    }

    @Test
    void LM04_15_4_instalmentWithResidueWithinTauIsIgnoredAndTheNextOldestDrivesDpd() {
        // Given instalment 1 (due 2027-01-10) has a rounding residue of 17 and instalment 2 (due 2027-02-10) is unpaid
        List<InstalmentDue> instalments = List.of(
                due(1, "2027-01-10", "17.00"),
                due(2, "2027-02-10", "184600.00"));
        // When τ = 1,000: instalment 1 is ignored, instalment 2 drives DPD (2027-02-10 .. 2027-03-20 = 38)
        DpdResult tolerant = DaysPastDue.compute(new DpdRequest(AS_OF, instalments, tau("1000.00")));
        assertEquals(38, tolerant.daysPastDue());
        assertEquals(2, tolerant.oldestUnpaidInstalment());
        // When τ = 0: the residue counts (2027-01-10 .. 2027-03-20 = 69)
        DpdResult strict = DaysPastDue.compute(new DpdRequest(AS_OF, instalments, TAU_0));
        assertEquals(69, strict.daysPastDue());
        assertEquals(1, strict.oldestUnpaidInstalment());
    }

    @Test
    void LM04_15_4_unpaidExactlyEqualToTauIsWithinTolerance() {
        DpdResult r = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(due(1, "2027-01-10", "1000.00")), tau("1000.00")));
        assertEquals(0, r.daysPastDue());
        assertNull(r.oldestUnpaidInstalment());
    }

    @Test
    void LM04_15_4_allInstalmentsPaidOrWithinTauGiveDpdZero() {
        DpdResult paid = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(
                due(1, "2027-01-10", "0.00"), due(2, "2027-02-10", "0.00")), TAU_0));
        assertEquals(new DpdResult(0, null, List.of(TAU_0)), paid);
        DpdResult withinTau = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(
                due(1, "2027-01-10", "3.00"), due(2, "2027-02-10", "999.99")), tau("1000.00")));
        assertEquals(0, withinTau.daysPastDue());
        assertNull(withinTau.oldestUnpaidInstalment());
        DpdResult none = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(), TAU_0));
        assertEquals(new DpdResult(0, null, List.of(TAU_0)), none);
    }

    @Test
    void LM04_15_4_asOfOnOrBeforeTheDueDateGivesDpdZero() {
        DpdResult before = DaysPastDue.compute(new DpdRequest(LocalDate.of(2027, 3, 9),
                List.of(due(1, "2027-03-10", "184600.00")), TAU_0));
        assertEquals(new DpdResult(0, null, List.of(TAU_0)), before);
        DpdResult onDueDate = DaysPastDue.compute(new DpdRequest(LocalDate.of(2027, 3, 10),
                List.of(due(1, "2027-03-10", "184600.00")), TAU_0));
        assertEquals(new DpdResult(0, null, List.of(TAU_0)), onDueDate);
        DpdResult dayAfter = DaysPastDue.compute(new DpdRequest(LocalDate.of(2027, 3, 11),
                List.of(due(1, "2027-03-10", "184600.00")), TAU_0));
        assertEquals(new DpdResult(1, 1, List.of(TAU_0)), dayAfter);
    }

    @Test
    void LM04_15_4_oldestIsByDueDateWhateverTheListOrderAndTiesGoToTheLowerNumber() {
        DpdResult unordered = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(
                due(3, "2027-03-10", "184600.00"),
                due(1, "2027-01-10", "184600.00"),
                due(2, "2027-02-10", "184600.00")), TAU_0));
        assertEquals(new DpdResult(69, 1, List.of(TAU_0)), unordered);
        DpdResult tie = DaysPastDue.compute(new DpdRequest(AS_OF, List.of(
                due(7, "2027-02-10", "10.00"),
                due(5, "2027-02-10", "10.00"),
                due(6, "2027-02-10", "10.00")), TAU_0));
        assertEquals(new DpdResult(38, 5, List.of(TAU_0)), tie);
    }

    static Stream<DpdRequest> unusableTerms() {
        InstalmentDue ok = due(1, "2027-03-10", "1.00");
        return Stream.of(
                new DpdRequest(null, List.of(ok), TAU_0),
                new DpdRequest(AS_OF, List.of(new InstalmentDue(1, null, Amount.of(1))), TAU_0),
                new DpdRequest(AS_OF, List.of(new InstalmentDue(1, LocalDate.of(2027, 3, 10), null)), TAU_0),
                new DpdRequest(AS_OF, List.of(due(1, "2027-03-10", "-1.00")), TAU_0),
                new DpdRequest(LocalDate.MAX, List.of(new InstalmentDue(1, LocalDate.MIN, Amount.of(1))), TAU_0));
    }

    @ParameterizedTest
    @MethodSource("unusableTerms")
    void LM04_unusableTermsAreRejected(DpdRequest request) {
        LoanMathInputException e = assertThrows(LoanMathInputException.class, () -> DaysPastDue.compute(request));
        assertEquals(LoanMathInputException.INVALID_TERMS, e.code());
    }

    @Test
    void LM04_documentationStatesEndOfDaySemanticsAndThatBrLsv004IsAppliedByLoanServicing() throws IOException {
        Path sources = Path.of(System.getProperty("smss.loanmath.mainSources"), "com/smss/loanmath/dpd");
        String entry = Files.readString(sources.resolve("DaysPastDue.java"));
        String request = Files.readString(sources.resolve("DpdRequest.java"));
        for (String doc : List.of(entry, request)) {
            assertTrue(doc.contains("End-of-day semantics") || doc.contains("End-of-day"), "end-of-day stated");
            assertTrue(doc.contains("BR-LSV-004") && doc.contains("loan-servicing"), "BR-LSV-004 delegation stated");
        }
        assertTrue(entry.contains("same-day receipts"), "same-day receipts stated");
        assertTrue(entry.contains("<i>not</i> applied here"), "BR-LSV-004 not applied here");
        String api = Files.readString(Path.of(System.getProperty("smss.loanmath.contractsDir"), "public-api.md"));
        assertTrue(api.contains("End-of-day") && api.contains("BR-LSV-004"), "public-api.md states both");
    }

    @Test
    void LM04_15_4_theTauCeilingIsANamedConstant() {
        // §15.4: "an MFI may set up to TZS 1,000" – the SRS bound on τ, not τ itself.
        assertEquals(Amount.of(1000), DaysPastDue.MAX_UNPAID_TOLERANCE);
    }
}
