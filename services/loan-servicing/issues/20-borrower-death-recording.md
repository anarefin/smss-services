# 20: Applying a borrower's death to open loans

**Requirements:** FR-LSV-080

**What to build:** When customer-origination records a member's death, loan-servicing applies it to every open loan of that member: sets the deceased flag, freezes penalties, and emits DeathRecorded so collections freezes contact and notifications suppresses SMS. Where the insurance module is on, a claim is opened (#22). Settlement by claim proceeds closes the loan as deceased_settled_by_insurance with surplus to the estate.

**Blocked by:** #07 Late penalties and maker-checker fee/interest waivers; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] FR-LSV-080: Given customer.MemberDeceased with certificate doc ref, every open loan of the member gets the deceased flag (state unchanged, §16.2) and DeathRecorded (loan, member, date, insured) is emitted (D-10).
- [ ] FR-LSV-080: After the death is recorded no penalty is charged on those loans.
- [ ] FR-LSV-080: Given the insurance module is off, no claim is opened and the loan remains for normal handling (including write-off with documented reason).
- [ ] Redelivered MemberDeceased is a no-op; tests named after requirement IDs; ≥90 % line coverage on service package.
