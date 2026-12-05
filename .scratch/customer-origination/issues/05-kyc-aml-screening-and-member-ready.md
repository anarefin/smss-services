# 05: NIDA e-KYC, AML screening and member readiness

**Requirements:** FR-MEM-003, FR-MEM-005, FR-MEM-006

**What to build:** A draft member is verified against NIDA through the integration hub and screened by the AML service; once KYC, duplicate checks, AML screening and consent are all complete the member becomes ready and customer.MemberReady is emitted. NIDA unavailability leaves the member kyc_pending, an AML hit holds the member for the MLRO, and the full status set (including inactive, blacklisted, deceased, exited) is enforced.

**Blocked by:** #03 Register individual and business members with duplicate detection; #04 Record and withdraw member consents; aml#01 Publish the aml contract: screening, risk, eligibility flag, MLRO case and STR APIs; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] NIDA verify calls the IdentityVerification port through integration-hub; stores response reference, match score and timestamp, never the raw biometric; record carries provider_mode = SIMULATED
- [ ] When SIM-NIDA returns unavailable (19.4 trigger), capture continues and the member is kyc_pending; a kyc_pending member cannot reach ready
- [ ] AML screening is a synchronous call to aml screenings; result clear / hit_held / review and the risk rating are stored on the member
- [ ] hit_held or review holds the member (under_review) for the MLRO; no tipping-off details stored beyond the outcome code
- [ ] Statuses: draft, kyc_pending, under_review, ready, inactive, blacklisted, deceased, exited; illegal transitions rejected with stable problem codes
- [ ] Blacklisting is internal only and requires reason and approver (maker-checker through an institution-iam task)
- [ ] Ready only when KYC verified, no open duplicate, AML clear and required consents valid; member status and customer.MemberReady outbox row (member, kyc ref) saved in one transaction
- [ ] Only a ready member can be used to start an application
- [ ] Tests named after FR-MEM-003, FR-MEM-005, FR-MEM-006 using provider-sim triggers; ≥90% line coverage on service package maintained
