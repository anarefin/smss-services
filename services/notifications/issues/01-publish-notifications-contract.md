# 01: Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view

**Requirements:** None in SPEC.md (contract only; D-01)

**What to build:** In a services/notifications/contracts CC branch, publish the list of events notifications subscribes to (§18.4 plus D-01, D-02, D-10, D-12, D-13 additions), an OpenAPI 3.1 file for template administration per event and language and for reading a notice's delivery status, and the reporting view. Producers can confirm their payloads carry what each notice needs.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] Subscription list covers every event in the notifications CONTRACTS.md, with the payload fields each template needs.
- [ ] Template API supports one template per event and language (sw, en) with versioning; state-changing calls require Idempotency-Key and document problem+json codes.
- [ ] Delivery-status read API returns message state (queued, sent, delivered, undelivered) and delivered-at per notice.
- [ ] Reporting view published (D-09).
- [ ] CONTRACTS-INDEX row and CC ledger section with PENDING lines for consumers of the delivery-status API.
- [ ] Contract publishes notifications.NoticeDelivered and notifications.NoticeUndelivered carrying the requester's correlationId, notice type, channel and provider delivered-at time (G2), with customer-origination and collections as consumers (PENDING ledger lines).
- [ ] Includes the cursor-paginated list/search endpoints that web-workspace screens need, per the web-workspace#01 screen map (G8).
