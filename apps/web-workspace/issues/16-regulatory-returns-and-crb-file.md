# 16: Regulatory returns and CRB file workspace

**Requirements:** UI for FR-CMP-001, FR-CMP-002, FR-CMP-003, FR-CMP-010, FR-CMP-011, FR-CMP-012, FR-CMP-013, FR-CMP-014, FR-CMP-015, FR-CMP-020, FR-CMP-021, FR-CMP-022, FR-CMP-023

**What to build:** The compliance officer sees the MFI's regulatory profile and reporting calendar. They take each return from generated through validated to approved (with MFA) and submitted, and handle corrections. They generate and validate the monthly CRB file, review bureau rejection files and work CRB disputes. Submissions go to the simulated regulator and bureaus, and the workspace shows their acknowledgements.

**Blocked by:** #04 Single task inbox with SLA, priority, delegation and decide; compliance-reporting#01 Publish the compliance-reporting contract

**Status:** ready-for-agent

- [ ] Calendar shows each obligation with its due date and state (scheduled, generated, validated or failed, approved, submitted).
- [ ] Validation failures are listed per rule; approval requires an MFA-level token, and the server's refusal is shown if the token is not MFA.
- [ ] Generate, approve and submit actions carry an `Idempotency-Key`; submission acknowledgements are labelled simulated.
- [ ] Return and CRB file downloads are audited exports (#03).
