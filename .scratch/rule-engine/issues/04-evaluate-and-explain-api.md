# 04: Evaluate and explain APIs with rule key and version on every decision

**Requirements:** FR-SHR-012, FR-SHR-013

**What to build:** A service calls POST /evaluate with rule keys and facts and gets a decision plus the rule key and version applied, chosen by jurisdiction, provider type and effective date (on the chassis clock), including any stricter MFI value. Screens call the explain API to show why something was blocked, citing the regulation. Evaluate meets p95 under 50 ms.

**Blocked by:** #03 Dated, versioned rule store seeded with the §4.2 Mainland rule set

**Status:** ready-for-agent

- [ ] Test FR-SHR-012: every evaluate response lists the rule key and version used for each rule applied, so callers can record them.
- [ ] Test FR-SHR-013 evaluate: p95 under 50 ms at the documented load on the Compose stack (cached active versions).
- [ ] Test FR-SHR-013 explain: Given a blocked decision, when the explain API is called with the rule key and version, then it returns the rule text, value and source citation in English or Kiswahili.
- [ ] A rule version whose effective_from is in the future is not applied before that date; past decisions can be re-explained with the version they used.
- [ ] Unknown rule key returns problem+json with a stable code.
- [ ] Evaluations are counted as a usage meter (D-23).
