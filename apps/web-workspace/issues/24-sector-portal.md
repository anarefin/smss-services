# 24: Sector portal for SSE, TAMFI, TAMIU and FSDT analysts

**Requirements:** UI for FR-CMP-062

**What to build:** Sector analysts sign in to a separate portal area and view the monthly anonymised sector indicators (RPT-S01 to RPT-S10) as tables and charts, with downloads. They see only aggregated data. MFI-level figures appear only for groups of at least 5 MFIs [Default] and only for indicator sets the MFIs have opted into.

**Blocked by:** #02 BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats; sector-reports#01 Publish the sector-reports contract

**Status:** ready-for-agent

- [ ] Analyst role sees only the sector portal; any MFI workspace route returns 403.
- [ ] Indicators RPT-S01 to RPT-S10 shown per month; suppressed cells are shown as suppressed, never as zero.
- [ ] Downloads are audited exports.
- [ ] Open question: no sector-reports query endpoint is in CONTRACTS-INDEX; it depends on sector-reports#01 publishing one (raised in #01).
