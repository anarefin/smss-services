# 05: Sync tracer: push commands, then pull deltas

**Requirements:** FR-DFA-020, FR-DFA-021, FR-DFA-022, FR-DFA-005

**What to build:** The officer taps Sync and the app first pushes its queued commands as one ordered batch, then pulls per-entity deltas into the encrypted store. Each command carries a client UUID, client timestamp, device sequence number, GPS and payload. The app applies the per-command results: accepted items become final, duplicates take the original result, rejected items show their reason code, and held items wait for supervisor review. Pull moves per-entity cursors forward, applies tombstones, and falls back to full resync only on new enrolment or cursor expiry. An app below the server's minimum version is told to update before it may push.

**Blocked by:** #01 Publish the DFA consumer contracts (sync, device enrolment, receipt signing payload); #04 Daily offline sign-in with PIN or biometric

**Status:** ready-for-agent

- [ ] FR-DFA-020: push always runs before pull; batches hold at most 200 commands or 5 MB, and larger queues split into several ordered batches.
- [ ] FR-DFA-020: every command carries client UUID (idempotency key), client timestamp, device sequence number, GPS and payload; the batch request carries an `Idempotency-Key`, so a retried batch after a dropped connection gives the same results.
- [ ] FR-DFA-021: per-command results are applied: accepted → final and read-only; duplicate → original result stored; rejected → shown in the error list with the localised reason code; held → shown as awaiting supervisor.
- [ ] FR-DFA-022: pull sends per-entity cursors, applies delta sets and tombstones, and saves the cursor only after its deltas are committed locally.
- [ ] FR-DFA-022: full resync happens only on new enrolment or when the server reports cursor expiry (over 30 days).
- [ ] FR-DFA-005: given the server reports this app version below the minimum, when the officer syncs, then nothing is pushed, queued items are kept, and an update prompt in the user's language explains why.
- [ ] Sync screen shows last sync time, pending item counts per type and the error list.
- [ ] Consumer contract tests against the collections stub from #01 are green for all four result types.
