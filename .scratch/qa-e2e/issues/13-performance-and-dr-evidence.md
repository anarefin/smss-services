# 13: Performance and recovery evidence on the pre-production-sized stack

**Requirements:** §24.4 (DR drill bullet); §24.1 Performance and DR levels

**What to build:** Load scenarios measure the §22.1 performance targets on the Compose stack at pre-production sizing, and a recovery exercise restores the stack from backup within the RPO and RTO targets, producing evidence for go-live.

**Blocked by:** #01 End-to-end harness: bring up the Compose stack, seed MFIs, drive provider-sim and simulated time; platform-compose#06 Backups with point-in-time recovery, restore test and recovery evidence

**Status:** ready-for-agent

- [ ] Load runs report each §22.1 target measured against its threshold.
- [ ] A restore from backup measures data loss against RPO and elapsed time against RTO (configured defaults 5 minutes / 4 hours, OI-23).
- [ ] Evidence pack produced for BoT and MFI boards.
- [ ] Open question: a DR-site failover drill is out of this edition (D-14); confirm a full restore drill is accepted as DR evidence for go-live.
