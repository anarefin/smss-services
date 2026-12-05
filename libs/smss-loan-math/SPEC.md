# smss-loan-math – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Versioned Java calculation library (schedules, accrual, back-dated recalculation, DPD, classification/provisioning, EAR, payoff, capital/liquidity) with golden test vectors; Kotlin port vectors shared with the DFA.

---

## 15. Calculation specifications

All money is held as integer TZS (no decimal minor unit in practice;
stored as NUMERIC(18,2) for safety, rounded half-up to whole shillings
at every posted amount). Rates are held as NUMERIC(9,6) annual decimals.
All calculations live in one shared, versioned Java library
(smss-loan-math) used by Loan Servicing, Origination (quotes and KFS)
and the DFA (Kotlin port with shared test vectors). Every calculation
has golden test vectors that must match to the shilling.

### 15.1 Schedule generation (reducing balance)

Periodic rate for the instalment amount, with nominal annual rate R and
the product's period length:

r = R \times \frac{d\_{period}}{365} \quad (\text{monthly products: } r
= R / 12)

Equal-instalment (annuity) amount for principal P over n instalments,
rounded to the product rounding unit (default TZS 100):

A = \frac{P \cdot r}{1 - (1 + r)^{-n}}

For each instalment k: interest = outstanding principal × r (for
actual/365 products, outstanding × R × actual days in the period ÷ 365),
principal = A − interest, and the last instalment takes the remaining
principal so the loan closes at exactly zero. Equal-principal products
use principal = P ÷ n each period and interest on the reducing balance.
Fees financed per instalment are added as a separate component.

Worked example (test vector TV-SCH-01): P = 1,000,000; R = 36%; monthly;
n = 6; rounding 100.

| No. | Interest | Principal | Instalment | Balance after |
|-----|----------|-----------|------------|---------------|
| 1   | 30,000   | 154,600   | 184,600    | 845,400       |
| 2   | 25,362   | 159,238   | 184,600    | 686,162       |
| 3   | 20,585   | 164,015   | 184,600    | 522,147       |
| 4   | 15,664   | 168,936   | 184,600    | 353,211       |
| 5   | 10,596   | 174,004   | 184,600    | 179,207       |
| 6   | 5,376    | 179,207   | 184,583    | 0             |

Total interest 107,583; total repayable 1,107,583.

### 15.2 Daily accrual

\text{accrual}\_{day} = \text{outstanding principal} \times
\frac{R}{365}

Accrued amounts are kept at 6 decimal places internally per loan and
posted rounded; the difference is trued up when the instalment's
interest falls due, so accrued interest at the due date equals scheduled
interest for that instalment. Accrual stops on classification Loss or
write-off (FR-LSV-010).

### 15.3 Back-dated payment recalculation

When a payment's value date V is before the loan's last processed date:
roll the loan state back to V (from the event history), apply the
payment, re-run each day from V to today (accrual, penalties, DPD),
compare with what was posted, and post only the differences as adjusting
entries dated today with value date V. Never edit past journals.

### 15.4 Days past due

DPD = \max(0,\\ \text{as-of date} - \text{due date of oldest instalment
with unpaid amount} \> \tau)

τ is the unpaid tolerance (default TZS 0 **\[Default\]**; an MFI may set
up to TZS 1,000 to ignore rounding residues). DPD is computed at end of
day after all same-day receipts. Group loans apply BR-LSV-004 on top.

### 15.5 Classification, provisioning and portfolio ratios

- Class from DPD using BR-LSV-006 (or BR-LSV-008 for housing loans),
  frozen at month-end.

- Required provision per loan = outstanding principal × class rate
  (BR-LSV-007). MFI total = sum over loans. Restructured loans keep
  their class per FR-LSV-042.

- PAR(x) = outstanding principal of loans with DPD \> x ÷ total
  outstanding principal. Reported at x = 1, 30, 60, 90 (PAR 1, PAR 30,
  PAR 90 as named in SRC-03, plus PAR 60).

- Write-off ratio, portfolio yield, operating expense ratio and
  repayment rate defined in the report catalogue (section 20).

### 15.6 Effective annual rate (EAR)

The EAR disclosed in the KFS and agreement (reg. 39(2)(d)) is computed
from all borrower cash flows, including every mandatory fee and premium,
against the net amount actually received. Solve for the periodic
internal rate i, with m periods per year:

P\_{net} = \sum\_{k=1}^{n} \frac{CF_k}{(1 + i)^{t_k}}, \qquad EAR = (1 +
i)^{m} - 1

The nominal annual equivalent (i × m) is also shown. Test vector
TV-EAR-01: TV-SCH-01 with a 2% processing fee (TZS 20,000) deducted at
payout gives monthly i = 3.6129%, nominal 43.35%, EAR 53.10%. BoT may
prescribe a standard formula; if so it replaces this one in the rule
engine (OI-16).

### 15.7 Payoff quote

\text{Payoff}(D) = \text{principal outstanding} + \text{interest accrued
to } D + \text{fees and penalties due}

No future interest and no early-settlement fee (BR-LSV-003; LC-02).

### 15.8 Capital and liquidity

\text{Liquid assets ratio} = \frac{\text{cash} + \text{bank balances
(excl. segregated collateral account)} + \text{eligible T-bills and
bonds}}{\text{total assets}}

Core capital = paid-up share capital + capital grants + reserves +
retained earnings (incl. current-year profit or loss), compared with
BR-FIN-002.
