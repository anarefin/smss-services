# 07: Per-MFI status page, incident notices and planned-maintenance announcements

**Requirements:** NFR-OPS-003, NFR-AVL-002

**What to build:** Each MFI can see a status page showing the health of the services it uses and any open incident notices. Planned maintenance is scheduled only outside 22:00–05:00 EAT windows as configured and announced at least 5 days ahead on the same page; an incident record captures the evidence an MFI needs for its BoT-reportable incident procedure.

**Blocked by:** #05 Alerting with on-call routing and availability measurement

**Status:** ready-for-agent

- [ ] A status page per MFI shows current component health derived from the monitoring stack and lists open and recent incidents; an MFI sees only its own notices and platform-wide ones (NFR-OPS-003).
- [ ] Incident notices can be created, updated and closed by SSE operations; each keeps timeline and evidence references for the MFI's incident procedure.
- [ ] A maintenance announcement is refused if it is less than 5 days ahead or falls outside the permitted window; window and notice period are configurable (NFR-AVL-002).
- [ ] The status page and its data are served from inside the Compose network and pass the no-egress test.
- [ ] Open question: NFR-AVL-002 says maintenance is "outside 22:00–05:00 EAT"; confirm whether maintenance is allowed only inside 22:00–05:00 (night window) or only outside it.
