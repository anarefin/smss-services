# 10: Quarterly rate and fee schedule publication

**Requirements:** FR-MEM-033, BR-CMP-007

**What to build:** Each quarter the service produces the rate and fee schedule per active product in Kiswahili and English, ready for newspaper and website publication, and staff record the publication date so compliance can verify quarterly publication within 5 working days.

**Blocked by:** #09 Product version activation with EAR preview; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] Schedule generated per product in sw and en from active product versions (rates, every fee, EAR) and rendered through the documents service
- [ ] Publication date recorded per quarter and product; the record is exposed in the reporting view
- [ ] Quarter deadline (5 working days) is a rule-engine value, not hard-coded
- [ ] Tests named after FR-MEM-033
