# 26: Board pack generator and display obligation notices

**Requirements:** FR-CMP-060, FR-CMP-063

**What to build:** A user generates the board pack covering portfolio quality, PAR trends, provisioning, capital and liquidity, complaints, audit findings status and regulatory calendar status, stored through documents. Branches can print display notices for audited statements (reg. 26) and complaint channels in Kiswahili and English (reg. 54(2)–(3)).

**Blocked by:** #05 Monthly and on-demand portfolio reports; #07 Finance reports – customer liabilities, suspense, funding and branch day; #15 Financial regulatory returns and capital outputs; #23 Complaints reporting to BoT and SLA performance; #25 Audit findings tracker; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-CMP-060: board pack contains all seven sections for the chosen period, each with the §20 header (period, MFI, generation time, rule versions) and stored as a document with hash
- [ ] FR-CMP-063: printable audited-statements notice and complaint-channel notice, each in Kiswahili and English
- [ ] Generation requests require Idempotency-Key; audit record written per generation and export
- [ ] Tests named after FR-CMP-060, FR-CMP-063
