# 03: Device enrolment with a hardware-backed key

**Requirements:** FR-DFA-001

**What to build:** An officer who has a one-time enrolment code from the MFI admin signs in online once with username, password and MFA. The app generates a hardware-backed key pair (StrongBox where available) and registers the public key, device ID, model, OS version and app version with institution-iam. From then on the device is bound to that user and MFI, and the first full pull of the officer's portfolio can start.

**Blocked by:** #01 Publish the DFA consumer contracts (sync, device enrolment, receipt signing payload); #02 Android app skeleton with encrypted local store and field-ready UI kit; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-DFA-001: given a valid one-time enrolment code and a successful online sign-in with MFA, when the officer enrols, then a Keystore key pair is created (StrongBox when available, otherwise TEE-backed) and the private key never leaves the Keystore.
- [ ] FR-DFA-001: registration sends public key, device ID, model, OS version and app version, with an `Idempotency-Key`, so a retried registration after a timeout does not create a second device.
- [ ] FR-DFA-001: after enrolment, the bound user and MFI are sealed in the encrypted store; signing in as a different user or MFI on the same device is refused with a localised reason.
- [ ] A used or expired enrolment code shows the server's problem+json code as a localised message; no local data is created.
- [ ] Enrolment marks the device for a full resync on its first sync (FR-DFA-022).
- [ ] Contract test against the institution-iam stub from #01 is green.
