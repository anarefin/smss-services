# 16: Load mode for performance tests

**Requirements:** SIM-009

**What to build:** A load mode in which the simulators sustain the NFR-CAP figures, so performance tests run against them instead of being limited by the test double: at least 300 C2B payments per second for 15 minutes and 50 payouts per second, with callbacks still delivered to the hub and the ledger still consistent with statements.

**Blocked by:** #10 SIM-MM collections, USSD push, reversals and statements from the simulator ledger; #11 SIM-BANK transfers, deposits, bounces and MT940/CSV statements

**Status:** ready-for-agent

- [ ] SIM-009: a load test drives at least 300 C2B payments per second for 15 minutes with no lost or duplicated ledger lines
- [ ] SIM-009: at least 50 payouts per second sustained with callbacks delivered
- [ ] After the run, the generated statement totals equal the simulator ledger totals (ledger-to-statement consistency)
- [ ] Batch C2B ingestion and ledger writes use the batch persistence path; load mode is a configuration switch, not a separate build
- [ ] Results recorded against the NFR-CAP figures; tests named after SIM-009
