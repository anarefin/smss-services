# 05: Keycloak realm, MFI organisations, token claims and password policy

**Requirements:** FR-SHR-020, FR-SHR-021, FR-SHR-022

**What to build:** institution-iam provisions the Keycloak realm for the environment and creates one Keycloak organisation per admitted MFI plus one for the SSE. Web users sign in with authorization code + PKCE; DFA users through the device-bound flow. Issued tokens carry sub, mfi_id, roles, scope, acr and device_id for DFA, under the configured lifetimes, and the realm enforces the password, lockout and MFA policy. A Keycloak event listener feeds logins and failed logins into the audit trail (D-03).

**Blocked by:** #03 MFI register import, admission check and tenant directory; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] FR-SHR-020: admitting an MFI creates its Keycloak organisation idempotently; the SSE organisation exists in every environment's realm
- [ ] FR-SHR-020: web client uses authorization code + PKCE; DFA client uses the device-bound flow
- [ ] FR-SHR-021: access token contains sub, mfi_id, roles, scope (portfolio, branch, region IDs or mfi), acr (MFA level) and device_id for DFA tokens
- [ ] FR-SHR-021: access token 5 minutes, refresh 30 minutes idle and 10 hours absolute are [Default] values read from the rule engine (key and version recorded on the applied realm configuration), not hard-coded
- [ ] FR-SHR-022: password minimum 10 characters; breached-password check against a bundled offline list with no external lookup; lockout after 5 failures for 15 minutes
- [ ] FR-SHR-022: MFA by TOTP app; SMS OTP allowed only as fallback for field-staff roles
- [ ] Login and failed-login events reach the audit outbox through the Keycloak event listener (D-03)
- [ ] No call leaves the Compose network (no external breached-password or identity service)
