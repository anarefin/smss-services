# audit – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Append-only, daily hash-chained audit log with WORM root hashes; search and export for internal auditors and BoT examiners.

---

### 13.6 Audit trail (event)

- **FR-SHR-070** Append-only audit log of logins, failed logins, data
  views of sensitive screens, every create, update, approval, rejection,
  export, configuration change, support access and DFA sync, with actor,
  mfi_id, IP or device, before and after values for changed fields.

- **FR-SHR-071** Tamper evidence: each daily partition is hash-chained
  and the daily root hash is stored in WORM storage.

- **FR-SHR-072** Internal auditors and BoT examiners can search and
  export the audit log for their MFI.
