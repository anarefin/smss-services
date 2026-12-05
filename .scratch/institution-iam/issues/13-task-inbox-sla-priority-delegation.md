# 13: Single task inbox with SLA, priority and delegation

**Requirements:** FR-SHR-031

**What to build:** Each user sees one inbox with every approval task they can act on, ordered by priority and SLA, regardless of which service raised it. A user going out of office names a delegate of the same or higher role, and their tasks appear in the delegate's inbox for the delegation period.

**Blocked by:** #12 Generic MakerChecker approval tasks with deterministic workflow IDs

**Status:** ready-for-agent

- [ ] FR-SHR-031: the inbox lists tasks the user is eligible to decide, with SLA due time, priority and deep link, filtered to the user's data scope
- [ ] FR-SHR-031: a delegate must hold the same or a higher role; a lower-role delegate is refused with a stable problem+json code
- [ ] FR-SHR-031: during the delegation window tasks appear in the delegate's inbox; maker and same-NIDA blocks still apply to the delegate
- [ ] Tasks past SLA are flagged in the inbox
- [ ] Cross-MFI isolation test on the inbox endpoint; RLS test on the delegation table
