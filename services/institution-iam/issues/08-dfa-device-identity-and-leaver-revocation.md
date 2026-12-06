# 08: DFA device enrolment, blocking and joiner-mover-leaver revocation

**Requirements:** FR-SHR-023

**What to build:** A branch manager issues a one-time enrolment code; the DFA app registers with it, sending its public key and app version, and institution-iam binds the device to the officer in Keycloak and emits institution.DeviceEnrolled for collections (D-11). A device can be blocked, which revokes the Keycloak binding and emits institution.DeviceBlocked. Deactivating a staff record disables the account, revokes all sessions and blocks every bound device within one minute.

**Blocked by:** #07 Staff records, Keycloak user link and bulk imports of branches, centres and staff

**Status:** ready-for-agent

- [ ] Enrolment code is single-use and time-limited; registering with a used or expired code is refused with a stable problem+json code
- [ ] Register saves the device (device, user, public key, app version) and the institution.DeviceEnrolled outbox row in one transaction
- [ ] Block records reason and blocked-at time, revokes the Keycloak device binding and emits institution.DeviceBlocked in the same transaction as the state change
- [ ] FR-SHR-023: deactivating a staff record disables the Keycloak account, revokes sessions and blocks every bound DFA device (with DeviceBlocked events) within 1 minute, measured in a component test
- [ ] Idempotency-Key on enrolment-code, register and block; RLS test on the device table; tests named after FR-SHR-023
