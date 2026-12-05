# 14: Finance ledger, manual journals and period close

**Requirements:** UI for FR-FIN-001, FR-FIN-002, FR-FIN-010, FR-FIN-013, FR-FIN-014, FR-FIN-030, FR-FIN-031, FR-FIN-050, FR-FIN-051, FR-FIN-052, FR-FIN-053, FR-FIN-060, FR-FIN-061

**What to build:** The finance lead and accountants keep the chart of accounts and posting rules, view the trial balance by period and branch, and post manual journals with attachments under maker-checker. They run provisioning and start and follow the month-end and year-end close, then download financial statements. They also record expenses and other income and keep the borrowings register. Journals are immutable, so corrections are shown as a reversal plus a new journal.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; finance#01 Publish the finance contract

**Status:** ready-for-agent

- [ ] Trial balance by period and branch; amounts as two-decimal strings shown with "TZS".
- [ ] Manual journal requires an attachment and an `Idempotency-Key`; it reaches the checker's inbox; the maker cannot approve.
- [ ] There is no edit or delete on posted journals; a correction is offered as reversal + replacement.
- [ ] A closed period refuses posting with PERIOD_CLOSED shown in the user's language; close progress shows each PeriodClose step.
- [ ] Provisioning rates below the regulatory minimum are refused by the server with the rule key shown.
