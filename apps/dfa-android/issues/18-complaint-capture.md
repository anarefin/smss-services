# 18: Complaint capture with acknowledgement number

**Requirements:** §14.3 Complaints module (no requirement ID)

**What to build:** The officer records a complaint from a member in the field: complainant, member and loan link, category and description. The app gives the complainant an acknowledgement number. The complaint is queued as a command and compliance-reporting owns it on sync.

**Blocked by:** #06 Officer portfolio on device, centre purge and Home screen; compliance-reporting#01 Publish the compliance-reporting contract

**Status:** ready-for-agent

- [ ] Complaint captures the fields in the compliance-reporting complaint contract (complainant, member link, loan link, channel = DFA, category, description, received date and time).
- [ ] An acknowledgement number is shown to the complainant at capture and can be printed or written down.
- [ ] Complaint command carries a client UUID; re-push is `duplicate`.
- [ ] Open question: the SPEC says the DFA "issues" the acknowledgement number, but compliance-reporting owns complaints. Is it a device-issued provisional number mapped on sync, or only available online?
