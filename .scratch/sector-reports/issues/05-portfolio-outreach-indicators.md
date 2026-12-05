# 05: Portfolio and borrower outreach indicators

**Requirements:** RPT-S01, RPT-S02, RPT-S05, RPT-S06

**What to build:** The monthly sector indicator run, tracer first: active borrowers, female and youth borrower shares, gross loan portfolio and PAR 30 by region, and average loan size with loan-size bands, all computed from the anonymised dataset and subject to opt-in and suppression.

**Blocked by:** #04 MFI opt-in per indicator set and minimum-group rule

**Status:** ready-for-agent

- [ ] RPT-S01: members with at least one open loan at period end (distinct hashed member keys)
- [ ] RPT-S02: share of active borrowers who are female and aged 18–35 [Default] – age band from the rule engine, key and version recorded
- [ ] RPT-S05: gross loan portfolio and PAR 30 by region, sector totals; money as NUMERIC(18,2)
- [ ] RPT-S06: average loan size and loan-size bands, sector totals; bands from configuration
- [ ] Each output carries month, generation time and rule versions; small cells suppressed
- [ ] Golden-vector tests named after each RPT ID
