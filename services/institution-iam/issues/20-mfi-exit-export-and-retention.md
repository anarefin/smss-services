# 20: MFI exit export, read-only retention and destruction certificate

**Requirements:** FR-PLT-032

**What to build:** On exit the MFI moves to exiting and receives a complete export within the configured number of working days: every table as UTF-8 CSV with a JSON schema and data dictionary, documents in original format, GL in standard trial-balance and journal layouts, and SHA-256 checksums. After the MFI confirms receipt it moves to exited, its data is retained read-only for the legal retention period, then destroyed with a certificate.

**Blocked by:** #19 MFI suspension and BoT management take-over; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-PLT-032: export deadline of 10 working days [Default] comes from the rule engine (key and version recorded) and is counted on the business calendar
- [ ] FR-PLT-032: export package holds every table as UTF-8 CSV with JSON schema and data dictionary, documents in original format, GL trial balance and journal, and a SHA-256 checksum per file
- [ ] FR-PLT-032: on confirmed receipt status becomes exited and every write for the MFI is refused (read-only)
- [ ] FR-PLT-032: after the retention period the data is destroyed and a destruction certificate is stored
- [ ] Open question: retention period by record class is not decided (OI-06, default 10 years); build it as a configurable parameter only
- [ ] Open question: institution-iam cannot read other services' schemas. Which contract produces each service's export (per-service export API, reporting store, or platform-compose job)?
