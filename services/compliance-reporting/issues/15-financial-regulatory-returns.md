# 15: Financial regulatory returns and capital outputs

**Requirements:** RPT-R01, RPT-R03, RPT-R04, RPT-R05, RPT-R06

**What to build:** Load the interim templates and calendar obligations for the financial regulatory outputs so they run through the return lifecycle: periodic BoT returns from closed books plus the loan snapshot at the same cutoff, the monthly classification and provisioning schedule, the annual financial statements pack, the capital and liquidity position (monthly and on breach) and the capital restoration plan within 30 days of a shortfall.

**Blocked by:** #14 Corrections and supersession of submitted returns

**Status:** ready-for-agent

- [ ] RPT-R01: periodic BoT returns (financial position, income, portfolio, classification and provisioning, other prescribed schedules) generated only from a closed period with the loan snapshot at the same cutoff; frequency from the template (reg. 50, OI-04)
- [ ] RPT-R03: loan classification and provisioning schedule, monthly, from the month-end snapshot
- [ ] RPT-R04: annual financial statements pack (4 statements + notes data) from the closed year; due within 4 months of year end
- [ ] RPT-R05: capital and liquidity position monthly; finance.CapitalBreach / LiquidityBreach creates an unscheduled return obligation
- [ ] RPT-R06: capital restoration plan obligation created on a capital shortfall with a due date 30 days later (deadline from the rule engine, key and version recorded)
- [ ] Each output carries the §20 header and follows the full lifecycle; tests named after each RPT ID
