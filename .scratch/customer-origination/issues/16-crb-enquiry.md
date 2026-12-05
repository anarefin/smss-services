# 16: Credit bureau enquiry through the hub

**Requirements:** FR-ORG-011, INT-006

**What to build:** After credit-information consent is verified, the appraiser runs a CRB enquiry through the integration hub (SIM-CRB-A or SIM-CRB-B); the report PDF and structured summary, bureau, enquiry reference and tariff cost are stored and linked to the application. During a bureau outage the application may proceed only if the product allows it and an approver records an override reason.

**Blocked by:** #04 Record and withdraw member consents; #15 Appraisal: eligibility, repayment capacity and recommendation; documents#01 Publish the documents contract; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] Enquiry refused with a stable problem code unless a valid credit_information consent exists
- [ ] Enquiry goes only through the CreditBureauEnquiry port; record carries provider_mode = SIMULATED
- [ ] Report PDF stored in the documents service; structured summary, bureau name, enquiry reference and cost (from the tariff table, INT-006) stored and linked
- [ ] Existing obligations from the structured summary feed the capacity calculation
- [ ] Bureau outage (19.4 trigger): proceed only if the product version allows crb_optional_on_outage and an approver records an override reason; otherwise recommend stays blocked
- [ ] Idempotency-Key on enquiry; RLS test for crb_enquiry; tests named after FR-ORG-011
