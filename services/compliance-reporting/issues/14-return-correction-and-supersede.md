# 14: Corrections and supersession of submitted returns

**Requirements:** FR-CMP-015

**What to build:** A submitted return that needs correcting is replaced by a new version that goes through the full lifecycle again (generate, validate, review, approve, submit); once the correction is submitted the original moves to `superseded` and stays readable. Deleting a submitted return requires the BoT prescribed form and also keeps the original as superseded.

**Blocked by:** #13 Return submission through the configured channel

**Status:** ready-for-agent

- [ ] FR-CMP-015: a correction creates a new return version linked to the original; the original is never updated or deleted
- [ ] The correction follows MFI approval (maker-checker task) and the BoT submission procedure before the original is marked `superseded`
- [ ] A deletion request without the BoT prescribed form document (FR-INS-013) is refused with a stable problem+json code; with it, the original is kept as `superseded`
- [ ] Version history is visible on the return and on its catalogue report
- [ ] Tests named after FR-CMP-015
