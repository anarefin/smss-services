# 09: Loan view with schedule, arrears and dated payoff quote

**Requirements:** §14.3 Loan view module (no requirement ID); §15 calculation reference copy

**What to build:** From a member, the officer opens a loan and sees its schedule, balance, arrears and a payoff quote, all offline from the last sync and clearly dated "as of last sync". Calculations on the device use the Kotlin port of smss-loan-math and must match the published golden test vectors to the shilling. The same port later serves the capacity calculator.

**Blocked by:** #06 Officer portfolio on device, centre purge and Home screen; smss-loan-math#01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [ ] Kotlin port of the payoff and capacity calculations passes 100% of the relevant golden vectors from the smss-loan-math JSON bundle (D-17), with 100% branch coverage on calculation code.
- [ ] Money held as exact decimals and rounded half-up to whole shillings at every shown amount; no floating point anywhere in calculation code.
- [ ] Loan view shows schedule lines, balance, arrears and payoff with a visible "as of <last sync date-time>" stamp.
- [ ] Payoff on a date after the last sync is either computed with the port and labelled as an estimate from last sync, or refused with a reason; it never looks like a live quote.
- [ ] Open question: who owns the Kotlin port (AGENTS.md implies dfa-mobile; smss-loan-math publishes only the vectors)? Confirm before starting.
