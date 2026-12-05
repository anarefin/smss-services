# 10: Capital and liquidity ratios

**Requirements:** §15.8

**What to build:** finance and compliance-reporting call the library with balance-sheet figures to get the liquid assets ratio and core capital, and a comparison of core capital against the minimum capital supplied from the rule engine (BR-FIN-002). Released as a minor version with vectors.

**Blocked by:** #01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [ ] Liquid assets ratio = (cash + bank balances excluding the segregated collateral account + eligible T-bills and bonds) ÷ total assets; the segregated collateral account is a separate input and is never counted.
- [ ] Core capital = paid-up share capital + capital grants + reserves + retained earnings (including current-year profit or loss, which may be negative).
- [ ] Core capital is compared with the minimum capital passed in by the caller (BR-FIN-002: TZS 20,000,000 or higher amount set by BoT for that MFI, from the rule engine with key + version), returning the shortfall or surplus.
- [ ] Total assets of zero returns a defined result rather than a division error.
- [ ] Golden vectors (e.g. TV-CAP-*, TV-LIQ-*) are added to the JSON bundle.
- [ ] 100 % branch coverage on this capability.
