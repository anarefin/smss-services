# 13: Centre meetings: due list, attendance, collections and education topic

**Requirements:** §14.3 Meetings module (no requirement ID)

**What to build:** At a centre meeting the officer opens the centre's due list from local data and records date, start and end time, GPS, attendance per member (present, absent, excused), the collections taken (each one a receipt from #10), the financial education topic delivered and notes. The meeting is queued as one command and synced. When two devices capture attendance for the same meeting, the server takes the union of present marks, so the device sends only what was captured on it.

**Blocked by:** #10 Cash receipt with gapless number, device signature and printed proof

**Status:** ready-for-agent

- [ ] Due list per centre from local data for today and the next 7 days, loading offline.
- [ ] Meeting record holds date, start and end time, GPS, attendance per member (present/absent/excused), collections, education topic (picklist) and notes, as listed in collections FR-COL-003.
- [ ] Collections taken in the meeting are normal signed receipts linked to the meeting.
- [ ] Meeting command carries a client UUID; a re-pushed meeting is `duplicate`.
- [ ] Meeting and attendance commands use the collections sync envelope and command catalogue (G4, see #01).
