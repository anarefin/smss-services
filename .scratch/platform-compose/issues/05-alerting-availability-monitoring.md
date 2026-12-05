# 05: Alerting with on-call routing and availability measurement

**Requirements:** NFR-OPS-002, NFR-AVL-001

**What to build:** Alert rules and routing so that service-down, error-rate and backlog conditions page the on-call rotation, with P1 alerts tracked against a 15-minute acknowledgement target, 24×7. Availability of the web and API entry points is measured by probes and reported monthly against the target split between 06:00–22:00 EAT and outside hours.

**Blocked by:** #04 Observability stack, health scraping and per-service / per-MFI dashboards

**Status:** ready-for-agent

- [x] Alert rules exist for service down, readiness failing, 5xx rate, outbox/relay backlog and replication-slot WAL retention (the threshold is a configurable parameter fed from the cdc-relay contract, default 10 GB).
  Note: the threshold is `SMSS_ALERT_WAL_RETENTION_BYTES` in deploy/alerting/params.env (10 GB). cdc-relay has no published contract yet, so CHANGE-REQUESTS row 10 asks it to publish the parameter and a delivery-backlog metric.
- [x] Alerts route to an on-call rotation by severity; P1 alerts record time to acknowledge and escalate when not acknowledged within 15 minutes (NFR-OPS-002).
- [x] Probes measure availability of APISIX-fronted web and API endpoints; a monthly report shows availability for 06:00–22:00 EAT against 99.5 % and outside hours against 99.0 % [Default] (NFR-AVL-001), both targets configurable.
  Note: the API probes cover every `/api/<service>/v1/` route. web-workspace has no APISIX route yet, so its targets go in deploy/alerting/prometheus/availability-web.yml once it has one.
- [x] Test NFR-OPS-002: Given a service is stopped, when the alert fires, then a P1 notification reaches the on-call route and the unacknowledged alert escalates after the configured 15 minutes.
- [x] Alert and probe definitions live as code in the repository.
