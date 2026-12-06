# 14: Go-live sign-off evidence pack: penetration test, counsel and BoT approvals, live-provider steps, runbooks

**Requirements:** §24.4 (manual and external bullets)

**What to build:** A tracked checklist and evidence pack for the go-live items that cannot be automated: penetration test with no open critical or high findings, counsel sign-off of the Mainland rule set (OI-01), BoT approval of each MFI's cloud contract and policy (OI-24), steps 1–4 of §19.8 and an INT-011 rerun per live provider before an MFI transacts real money, and operations runbooks, on-call rota and support model.

**Blocked by:** #12 Go-live automated proof: pilot end-to-end run, port contract suites and no-egress in every environment

**Status:** ready-for-agent

- [ ] Checklist item per §24.4 bullet with owner, evidence link and status; documented as a manual test where automation is impossible.
- [ ] Release is marked not-ready while any item lacks evidence.
- [ ] Per MFI, live-provider readiness is tracked separately and blocks real-money transacting only.
- [ ] Open question: OI-01 and OI-24 depend on external parties; confirm whether go-live for this simulated edition requires them or only records them as pending.
