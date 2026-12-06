# 18: Opening-balance certification, segregated-liability shortfall block and posting gate

**Requirements:** FR-PLT-020, FR-PLT-021, FR-PLT-022

**What to build:** In stage 4 the MFI finance lead reconciles customer count, every loan balance and GL to source. A shortfall between customer liabilities for cash collateral, guarantees or compulsory savings and the segregated bank balance blocks certification until a counsel-confirmed remediation reference (and any regulatory authorisation) is recorded. The finance lead then signs, with MFA, an opening-balance certificate PDF listing every adjustment with evidence, stored immutably; until it exists no financial transaction can be posted for the MFI.

**Blocked by:** #17 MfiOnboarding workflow with stage gates and compensation; documents#01 Publish the documents contract; finance#01 Publish the finance contract; loan-servicing#01 Publish the loan-servicing contract (OpenAPI, event schemas, reporting view); migration-service#01 Publish the migration-service contract (OpenAPI, events, reporting view)

**Status:** ready-for-agent

- [ ] FR-PLT-020: a liabilities-vs-segregated-balance shortfall blocks stage 4 with a stable problem+json code
- [ ] FR-PLT-020: the block lifts only when a counsel-confirmed remediation reference and any regulatory authorisation reference are recorded; the shortfall is never written off automatically
- [ ] FR-PLT-021: the certificate PDF is generated through documents from the reconciliation results, lists every adjustment with its evidence, is signed electronically by the finance lead with an MFA-level token (acr), and is stored immutably (no update or delete)
- [ ] FR-PLT-022: before the certificate exists the MFI's status is not certified and any financial posting attempt for that MFI is refused
- [ ] Issuing the certificate publishes institution.MfiStatusChanged with postingAllowed=true; before that postingAllowed=false (G3).
- [ ] Open question: which contracts supply reconciliation totals (customer count, loan balances, GL, segregated liability balance) to institution-iam — migration-service, finance, loan-servicing APIs are not listed in CONTRACTS.md
- [ ] Amounts are NUMERIC(18,2)/chassis Money; tests named after FR-PLT-020..022
