# 07: Marketing messages only to members with marketing consent

**Requirements:** FR-SHR-053, BR-MEM-006

**What to build:** Any message classed as marketing is sent only to members with a separate opt-in marketing consent, checked against customer-origination at send time; members without consent are skipped and the skip is recorded.

**Blocked by:** #03 Tracer: member registered event to SMS through the hub with MFI sender ID and language templates; customer-origination#01 Publish the customer-origination contract; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Templates are classed as service or marketing.
- [ ] Test FR-SHR-053: Given a member without marketing consent, when a marketing message is sent, then it is not sent and the skip is recorded; with consent, it is sent.
- [ ] The consent check records the rule key and version of BR-MEM-006 from the rule engine.
- [ ] Service notices are never blocked by the marketing filter.
- [ ] Open question: no event or API in the contracts triggers marketing messages; confirm the source (for example an MFI campaign API) before building beyond the filter.
