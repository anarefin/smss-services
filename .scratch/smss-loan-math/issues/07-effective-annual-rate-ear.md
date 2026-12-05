# 07: Effective annual rate (EAR) for KFS and agreement

**Requirements:** §15.6, TV-EAR-01

**What to build:** customer-origination calls the library when producing the KFS and agreement to get the EAR and nominal annual equivalent from every borrower cash flow (instalments, mandatory fees and premiums) against the net amount actually received (reg. 39(2)(d)). Released as a minor version.

**Blocked by:** #02 Schedule generation (reducing balance: annuity, equal principal, actual/365, financed fees)

**Status:** ready-for-agent

- [ ] Solve P_net = Σ CF_k ÷ (1 + i)^t_k for the periodic internal rate i; EAR = (1 + i)^m − 1; nominal annual equivalent = i × m.
- [ ] Every mandatory fee and premium is included whether deducted at payout (reduces P_net) or paid with instalments (adds to CF_k).
- [ ] TV-EAR-01: Given the TV-SCH-01 schedule with a 2 % processing fee (TZS 20,000) deducted at payout, when EAR is computed, then monthly i = 3.6129 %, nominal = 43.35 % and EAR = 53.10 % at the stated precision.
- [ ] The solver converges deterministically with a documented tolerance and iteration cap, uses exact decimal arithmetic, and returns a stable error when no solution exists (e.g. cash flows never exceed P_net).
- [ ] The formula is selectable by a caller-supplied method identifier so a BoT-prescribed formula (OI-16) can replace it through the rule engine without changing callers.
- [ ] 100 % branch coverage on this capability.
