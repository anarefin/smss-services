package com.smss.loanmath.portfolio;

import com.smss.loanmath.Api;
import com.smss.loanmath.Stability;
import com.smss.loanmath.param.RuleValue;
import java.time.LocalDate;
import java.util.List;

/**
 * §15.5 input: classify one loan. The month-end freeze is loan-servicing's responsibility.
 *
 * @param loanId caller's loan reference, echoed
 * @param asOf as-of date
 * @param daysPastDue DPD from §15.4
 * @param bands class bands for the loan type (general BR-LSV-006, housing BR-LSV-008)
 * @param restructuredHeldClass class held by a restructured loan (FR-LSV-042), or null
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-loan-math#05")
public record ClassificationRequest(
        String loanId,
        LocalDate asOf,
        int daysPastDue,
        RuleValue<List<ClassBand>> bands,
        LoanClass restructuredHeldClass) {
}
