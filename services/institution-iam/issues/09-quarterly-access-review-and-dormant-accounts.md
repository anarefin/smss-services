# 09: Quarterly access review report and dormant-account disabling

**Requirements:** FR-SHR-024

**What to build:** Each quarter an MFI admin (or SSE on its behalf) gets an access review report listing every user, their roles, last login and dormant accounts. A scheduled job disables accounts with no login for the configured dormancy period and records why.

**Blocked by:** #05 Keycloak realm, MFI organisations, token claims and password policy; #07 Staff records, Keycloak user link and bulk imports of branches, centres and staff

**Status:** ready-for-agent

- [ ] FR-SHR-024: report per MFI lists users, roles, last login and dormant accounts, and contains only that MFI's users (cross-MFI isolation test)
- [ ] FR-SHR-024: accounts with no login for 60 days [Default] are disabled; the period comes from the rule engine with key and version recorded on each disabling
- [ ] Each disabling writes an audit record with the reason; disabling is idempotent across job reruns
- [ ] Last-login data comes from Keycloak directly (no other service)
