# 12: SIM-CRB-A and SIM-CRB-B enquiry, monthly file validation and disputes

**Requirements:** SIM-CRB-A, SIM-CRB-B

**What to build:** Two bureau simulators. An enquiry returns a PDF report and a structured summary matching the person's seeded credit profile. The monthly data file is accepted, validated against the interim CRB schema from #01, and answered with acceptance and rejection files. Testers inject bureau disputes from the console, which the simulator delivers to the hub, and can inspect each bureau's inbox.

**Blocked by:** #06 Outcome palette, signed callback delivery to the hub and outage windows

**Status:** ready-for-agent

- [ ] Enquiry returns a report matching the seeded profile (clean, thin, active elsewhere, adverse, written off), as PDF plus structured summary
- [ ] NIDA number ending 9011 → enquiry timeout; ending 9012 → bureau outage (FR-ORG-011 outage route)
- [ ] Monthly file validated against the interim CRB schema version it declares; a row with an invalid identity field is listed in the rejection file; valid rows in the acceptance file
- [ ] `GET /sim/v1/crb/{profile}/inbox` lists received files with their validation outcome
- [ ] `POST /sim/v1/crb/{profile}/disputes` injects a dispute for a subject and delivers it to the hub; requires Idempotency-Key; audited
- [ ] SIM-CRB-A and SIM-CRB-B keep independent state; RLS test per new table; tests named after the SIM-CRB trigger rows
