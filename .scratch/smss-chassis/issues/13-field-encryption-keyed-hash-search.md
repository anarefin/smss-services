# 13: Field-level encryption with keyed-hash search for NIDA number, phone and date of birth

**Requirements:** FR-SHR-090

**What to build:** A service marks NIDA number, phone and date of birth fields as protected; the chassis encrypts them at field level with keys from Vault before they reach the database and stores a keyed hash beside each so the service can search by exact value without decrypting.

**Blocked by:** #02 Tenant context + RLS (tenant-scoped connections for JPA and JdbcTemplate, zero rows without tenant); platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [x] Protected fields are stored encrypted; a direct database read shows no plaintext.
- [x] Exact-match search on a protected field works through the keyed hash and returns only the caller's MFI rows.
- [x] Keys come from Vault, never from configuration files; key rotation re-encrypts without downtime.
- [x] Test FR-SHR-090: Given a member saved with a NIDA number, when searched by that number, then the member is found and the stored column is ciphertext.
