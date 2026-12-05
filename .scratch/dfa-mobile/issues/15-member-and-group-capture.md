# 15: Member registration and group/centre work in the field

**Requirements:** §14.3 Members and Groups-and-centres modules (no requirement ID)

**What to build:** The officer registers an individual member offline, captures ID and photos, records consents with signature, and adds the member to a group. When online, they can run a NIDA verification. For groups, they can form a group, record training sessions, recognise the group and request a change to the meeting schedule. Each action is a queued command that customer-origination validates and owns on sync. Server identity fields win on conflict, and device edits that lose become a review task on the server.

**Blocked by:** #06 Officer portfolio on device, centre purge and Home screen; #07 Background sync over weak networks with resumable photo upload; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] Register member captures the fields in the customer-origination member contract; ID and photos are stored encrypted and uploaded in chunks.
- [ ] Consents captured with an on-device signature, GPS and timestamp.
- [ ] Group actions: form group, record training session, recognise group, request a meeting-schedule change, each a queued command with client UUID.
- [ ] NIDA verify is offered only when online; offline it is blocked with a localised reason. Results come from the simulator behind integration-hub and are shown as simulated (provider_mode = SIMULATED).
- [ ] After a conflicting pull, server values win for identity fields and the device shows that the officer's edit was sent for review.
- [ ] Open question: the NIDA verify call path and the group and consent commands are not in this package's contracts (see #01).
