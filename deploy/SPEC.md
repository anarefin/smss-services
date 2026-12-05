# platform-compose – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../SHARED-CORE.md`.

**Scope:** Gradle Kotlin-DSL root and convention plugins, one Docker Compose project running every service plus PostgreSQL, Keycloak, Temporal, APISIX, Vault, MinIO, ClamAV, Maven repo and observability; internal networks for no-egress; CI pipeline (D-14, D-15).

> **D-14 / D-15 override:** deliver Docker Compose and the Gradle build instead of Kubernetes/Helm/Argo CD/Istio. Treat §21.5, §22.2 and §22.6 below as targets and implement what a Compose deployment can carry; HA/DR clustering is out of this edition.

---

### 21.5 Environments

| Environment             | Purpose                                                                 | Data                               |
|-------------------------|-------------------------------------------------------------------------|------------------------------------|
| Dev                     | Per-team integration, with simulators and simulated time                | Synthetic                          |
| Test / QA               | Functional and regression testing                                       | Synthetic + anonymised samples     |
| UAT                     | MFI acceptance, with provider simulators playing the outside world      | Anonymised copies with MFI consent |
| Pre-production          | Performance, DR drills, release rehearsal                               | Production-sized synthetic         |
| Demo                    | Stakeholder demonstrations with simulators and simulated time (SIM-007) | Synthetic                          |
| Production (primary DC) | Live, once live adapters are in place (19.8); not used in this edition  | Live                               |
| DR (secondary DC)       | Warm standby                                                            | Replicated live                    |

Production personal data never leaves production; lower environments use
synthetic or irreversibly anonymised data.

### 22.2 Availability and recovery

| ID          | Requirement                         | Target                                                                                                                                                               |
|-------------|-------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| NFR-AVL-001 | Availability, web and APIs          | 99.5% monthly, measured 06:00–22:00 EAT; 99.0% outside **\[Default\]**                                                                                               |
| NFR-AVL-002 | Planned maintenance                 | Outside 22:00–05:00 EAT, announced 5 days ahead; DFA keeps working offline                                                                                           |
| NFR-AVL-003 | RPO                                 | 5 minutes for all transactional data **\[Default\]** (OI-23)                                                                                                         |
| NFR-AVL-004 | RTO                                 | 4 hours to full service at the DR site **\[Default\]**                                                                                                               |
| NFR-AVL-005 | DR drills                           | Failover drill twice a year with evidence pack for BoT and each MFI's board                                                                                          |
| NFR-AVL-006 | Backups                             | Daily full + continuous WAL archiving; 35 days point-in-time; monthly backups kept 12 months, yearly 10 years; restore tested monthly                                |
| NFR-AVL-007 | Zero loss of confirmed money events | A confirmed receipt or payout settlement acknowledged to a user or provider must survive any single-site failure (synchronous commit to a standby in the primary DC) |

### 22.6 Operability

- **NFR-OPS-001** Every service exposes health, readiness and metrics
  endpoints; dashboards per service and per MFI (business KPIs: receipts
  per hour, pending postings, exceptions).

- **NFR-OPS-002** Alerting with on-call rotation; P1 incidents
  acknowledged in 15 minutes, 24×7.

- **NFR-OPS-003** Each MFI sees a status page and incident notices;
  BoT-reportable incidents follow the MFI's incident procedure with SSE
  evidence.

### 19.1 Hub requirements (INT-005 only)

> **Reference copy.** Owned and implemented by `integration-hub`. Included here because this package must conform to it. Do not implement the server side here.


- **INT-005** No external calls. No SMSS service, including the hub and
  the simulators, opens a connection to a host outside the SMSS
  environment at run time. Network policy and mesh egress rules deny all
  external destinations; build-time package mirrors are the only
  exception and are not reachable from running workloads. An automated
  test in every environment proves that egress to the internet is
  refused.
