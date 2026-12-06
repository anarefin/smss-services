# 03: Synthetic Tanzanian seed data and per-MFI reset

**Requirements:** SIM-008

**What to build:** Seed generators that fill every simulator with synthetic Tanzanian data for each MFI: a population registry (citizens with Kiswahili and English names, reserved-range NIDA numbers, regions and districts), credit profiles for that population, wallets with registered names, paybills and float per MFI, bank accounts including the segregated collateral account, undeliverable SMS ranges and master policies. Generation is seeded so the same seed always yields the same data. A tester can reset one MFI's simulator state back to its seed with one call and see the seeded counts.

**Blocked by:** #02 provider-sim service skeleton on smss-chassis, isolated to the hub

**Status:** ready-for-agent

- [ ] SIM-008: names are drawn from Kiswahili and English name sets; NIDA numbers are 20 digits in a reserved test range; MSISDNs are in the 2557 format and flagged as test numbers; amounts are TZS; addresses use Tanzanian regions and districts
- [ ] SIM-008: no real personal data is loaded; a test asserts every seeded NIDA number lies in the reserved range and every MSISDN carries the test flag
- [ ] Population size per environment is a configurable parameter, seeded default 5,000 citizens [Default] (simulator configuration, not a hard-coded value)
- [ ] Credit profiles cover clean, thin file, active loans elsewhere, adverse listing and written off
- [ ] Wallet registry, paybill and float per MFI; bank accounts per MFI including the segregated collateral account
- [ ] Same seed → identical generated data on two runs (byte-for-byte comparison of a seeded MFI)
- [ ] `POST /sim/v1/reset?mfi=` restores only that MFI's simulator state to its seed; other MFIs' state is unchanged; requires Idempotency-Key; audited
- [ ] RLS test for every new seed table (registry, credit profiles, wallets, accounts, policies)
- [ ] Coverage ≥90 % lines on the service package; tests named after SIM-008

## Comments

- BitsPay comparison, 2026-12-06. These are design notes; SPEC.md (SIM-008) and DECISIONS.md take precedence.
  - Make the seed safe to re-run: seeding an MFI that already has state is a no-op, not a duplicate. BitsPay's seeder uses a deterministic `Idempotency-Key seed-<step>-<n>` for every write.
  - Hold readiness until the seed has finished, so a dependent's `depends_on: service_healthy` and the qa-e2e harness never see a half-seeded simulator.
  - Reset keeps simulator state consistent with what the platform already booked. BitsPay's mock never resets bank state alone; only the full stack reset wipes it. Consider rejecting a per-MFI reset while that MFI still has open platform operations, or document the risk.
