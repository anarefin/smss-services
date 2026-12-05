# 18: AML alerts, cases and STR filing (MLRO)

**Requirements:** UI for FR-CMP-050, FR-CMP-051, FR-CMP-052, FR-CMP-053, FR-CMP-054

**What to build:** The MLRO works AML alerts from transaction monitoring and turns them into cases with investigation notes and attachments. They decide each case and file STRs to the simulated FIU, and see members' CDD risk ratings. AML screens are available only to the MLRO, and internal auditors see them read-only.

**Blocked by:** #03 Audit of sensitive-screen views and exports; #04 Single task inbox with SLA, priority, delegation and decide; aml#01 Publish the aml contract: screening, risk, eligibility flag, MLRO case and STR APIs

**Status:** ready-for-agent

- [ ] Alert and case lists only for the MLRO (C/A) and read-only roles in §3.2; other roles get 403 shown with its localised message.
- [ ] Every AML screen view is audited (#03).
- [ ] STR filing carries an `Idempotency-Key`; the FIU acknowledgement is labelled simulated.
- [ ] Open question: the SPA must never show that a member is under AML review to non-AML roles (tipping-off). Confirm which flags other screens may show (for example the neutral refer_to_mlro flag, D-21).
