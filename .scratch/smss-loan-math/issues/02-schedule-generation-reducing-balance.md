# 02: Schedule generation (reducing balance: annuity, equal principal, actual/365, financed fees)

**Requirements:** §15.1, TV-SCH-01

**What to build:** Callers (origination quotes and KFS, loan-servicing at disbursement, migration-service in history mode, the DFA via the Kotlin port) pass principal, nominal annual rate, period length, number of instalments, product method and rounding unit, and receive the full repayment schedule with interest, principal, financed-fee component, instalment and balance after for each instalment. Released as a new minor version with the vectors added to the bundle.

**Blocked by:** #01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [x] Periodic rate r = R × d_period ÷ 365, and r = R ÷ 12 for monthly products.
- [x] Equal-instalment amount A = P·r ÷ (1 − (1 + r)^−n), rounded to the product rounding unit supplied by the caller (default TZS 100 **[Default]**, from the rule engine with key + version, never hard-coded).
- [x] For each instalment: interest = outstanding principal × r (actual/365 products: outstanding × R × actual days in the period ÷ 365), principal = A − interest; the last instalment takes the remaining principal so the balance closes at exactly zero.
- [x] Equal-principal products: principal = P ÷ n each period, interest on the reducing balance.
- [x] Fees financed per instalment appear as a separate component and are not mixed into interest or principal.
- [x] TV-SCH-01: Given P = 1,000,000, R = 36 %, monthly, n = 6, rounding 100, when the schedule is generated, then each row matches §15.1 to the shilling (instalments 1–5 = 184,600; instalment 6 = 184,583 with principal 179,207 and interest 5,376), total interest = 107,583 and total repayable = 1,107,583.
- [x] Additional golden vectors cover equal-principal, actual/365, financed fees and a non-default rounding unit; each new vector is computed independently of the library (e.g. reviewed spreadsheet) and added to the JSON bundle.
- [x] Only reducing-balance methods are offered (BR-MEM-002); there is no flat-rate generator.
- [x] 100 % branch coverage on this capability; tests named after the vector IDs.
