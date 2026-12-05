# 04: Daily hash chain with root hash stored in WORM storage and verification

**Requirements:** FR-SHR-071

**What to build:** Records within each daily partition are hash-chained per MFI; at day close the root hash is computed and written to the MinIO object-lock (WORM) bucket. A verification API recomputes a day's chain and compares it with the stored root, so any tampering is detected.

**Blocked by:** #03 Append-only ingestion of audit records from every service; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] Each record stores the hash of its content plus the previous record's hash, computed at insert under concurrency without gaps.
- [ ] At day close (chassis clock) the root hash per MFI is written to the WORM bucket; a second write for the same day is refused.
- [ ] Test FR-SHR-071: Given a closed day, when one record is altered directly in the database, then verification reports the day as broken and raises exception.Raised.
- [ ] Late-arriving records for a closed day go into the current day's chain with their original timestamp; closed days never change.
- [ ] Verification results are audited.
