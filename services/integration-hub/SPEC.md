# integration-hub – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** The only component that talks to providers: 13 provider-neutral ports, simulator adapters, per-MFI binding in Vault, timeouts/retries/circuit breakers, signed callback intake, metering, SIMULATED marking, contract suites.

---

## 19. External integrations (simulated in this edition)

In this edition no SMSS component calls an outside organisation. Every
capability that version 0.9 assigned to an external party is served by
the Provider Simulator Suite (provider-sim), a service the SMSS team
builds and owns. The integration hub stays the only component that talks
to providers: it calls the simulators through the same provider-neutral
ports and adapter pattern a live provider will use. Business services,
the payment tracker and Finance cannot tell a simulator from a real
provider, so the whole business domain, including every exception route,
can be built, tested and demonstrated now. Live providers are added
later as one adapter per provider plus configuration (19.8), with no
change to business services.

### 19.1 Hub requirements

- **INT-001** One port per capability: IdentityVerification,
  CreditBureauEnquiry, CreditBureauFile, Payout, Collection,
  AccountNameLookup, StatementFetch, Sms, Email, RegulatorySubmission,
  FiuSubmission, Insurance, ScreeningLists. Each port has a
  provider-neutral request and response model and one outcome taxonomy:
  ACCEPTED, SUCCEEDED, FAILED (with a provider-neutral reason code),
  UNKNOWN, UNAVAILABLE. In this edition every port has one
  implementation, the simulator adapter.

- **INT-002** Adapter binding is configuration per MFI and capability:
  provider profile (for example sim-mpesa, sim-airtel, sim-crb-a), mode,
  endpoint and credentials. Mode accepts only simulator in this edition;
  the value live is reserved and rejected by validation. Simulator
  credentials are generated per MFI at onboarding and stored in Vault
  under the MFI's path exactly as live credentials will be, so
  credential handling is exercised. No credential appears in logs,
  config files or images.

- **INT-003** Outbound calls: timeouts per provider profile, retries
  only for idempotent operations, circuit breaker per provider per MFI,
  and full request and response logging with personal data masked. These
  apply to simulator calls unchanged; simulator latency and outage
  windows (SIM-004) exercise them.

- **INT-004** Inbound callbacks: simulators deliver callbacks to the
  hub's callback endpoint over TLS, signed with HMAC-SHA256 per provider
  profile and checked against a per-profile source allow-list; routed to
  the MFI by the receiving account or shortcode; stored raw before
  processing; acknowledged within the profile's deadline; processed
  asynchronously. The hub applies the same checks it will apply to a
  live provider.

- **INT-005** No external calls. No SMSS service, including the hub and
  the simulators, opens a connection to a host outside the SMSS
  environment at run time. Network policy and mesh egress rules deny all
  external destinations; build-time package mirrors are the only
  exception and are not reachable from running workloads. An automated
  test in every environment proves that egress to the internet is
  refused.

- **INT-006** All provider usage, including simulator calls, is metered
  per MFI (FR-PLT-040) and priced from a configurable tariff table per
  provider profile, so cost-allocation statements can be built and
  tested before real prices are known.

- **INT-007** Every record produced through a simulator carries
  provider_mode = SIMULATED: payment attempts, KYC results, CRB reports,
  SMS, emails, submissions, statements. Screens, PDFs and exported files
  built from such records carry the watermark "SIMULATED – not a real
  transaction or regulatory submission". Records with provider_mode =
  SIMULATED can never be migrated into an environment bound to live
  providers.

### 19.6 Integration acceptance

- **INT-010** Every adapter passes, against its simulator: happy path;
  provider timeout with unknown outcome (no blind resend); duplicate
  callback; late callback after status query; out-of-order callbacks;
  malformed or unsigned callback (rejected and logged); callback for
  unknown account (platform exception); insufficient float; name
  mismatch; reversal after success; provider outage (circuit opens, work
  queues, no data loss).

- **INT-011** End-to-end proof on synthetic Tanzanian data with
  simulators before acceptance of the lending and accounting core:
  origination, verified payout, activation, repayment allocation,
  balanced accounting, reversal and reconciliation against
  simulator-generated statements (WP2 §9–10).

- **INT-012** Each port has a provider-neutral contract test suite. The
  simulator adapter passes it in this edition; any future live adapter
  must pass the same suite before it can be bound to an MFI.

Acceptance (INT-010): Given trigger 903 on beneficiary MSISDN M, when
payout P to M times out, then no second instruction is sent, the attempt
stays unknown, the status query returns SUCCEEDED after 10 minutes, and
P is settled exactly once with the simulator's provider reference.

### 19.7 Real counterparties replaced

For the later switch to live, these are the expected counterparties
behind each simulator. Each must be confirmed with technical
specifications (OI-11, OI-12, OI-14, OI-15, OI-18). Provider names are
expected counterparties and were not verified against current licences.

| Simulator            | Expected live counterparty                                                                                 | Live pattern                                                  |
|----------------------|------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------|
| SIM-NIDA             | National Identification Authority                                                                          | Sync API through approved access channel                      |
| SIM-CRB-A, SIM-CRB-B | Licensed credit reference bureaux (expected: Creditinfo Tanzania; Dun & Bradstreet Credit Bureau Tanzania) | Sync API for enquiry; SFTP or API for file                    |
| SIM-MM               | Mobile money operators (expected: M-Pesa, Mixx by Yas, Airtel Money, HaloPesa, AzamPesa)                   | Async API with callbacks                                      |
| SIM-BANK             | Partner banks; TIPS via bank                                                                               | Bank API or host-to-host files (MT940, CSV)                   |
| SIM-SMS              | Licensed SMS aggregator; sender ID per MFI registered with TCRA                                            | HTTP API                                                      |
| SIM-EMAIL            | Email relay in Tanzania                                                                                    | SMTP with DKIM                                                |
| SIM-BOT              | Bank of Tanzania                                                                                           | Portal upload (manual, with evidence) until an API is offered |
| SIM-FIU              | Financial Intelligence Unit                                                                                | FIU-prescribed system (expected goAML)                        |
| SIM-INS              | Licensed insurers (optional module)                                                                        | SFTP or API                                                   |
| SIM-LIST             | UN sanctions list; FIU designations; PEP source                                                            | File download or API                                          |

### 19.8 Path to live integration (outside this edition)

| Step                                            | What changes                                                                                                                                     | What does not change                                                  |
|-------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------|
| 1 Obtain the provider specification and sandbox | One live adapter class per provider implementing the port; provider profile with finality rules                                                  | Business services, payment tracker, events, posting rules, data model |
| 2 Prove the adapter                             | Passes the port contract suite (INT-012) and INT-010 against the provider sandbox; nightly sandbox contract tests added                          | Simulator suites keep running in CI                                   |
| 3 Register per MFI                              | Real credentials in Vault, IP allow-lists, TCRA sender ID, paybill and bank accounts; the INT-005 egress rule opened for that provider host only | Adapter code                                                          |
| 4 Pilot switch                                  | Binding mode for one pilot MFI changed from simulator to live; INT-011 repeated on live providers                                                | Other MFIs stay on simulators until they switch                       |
| 5 Production                                    | Simulator bindings disabled in production; provider-sim not deployed there; SIMULATED records never enter production (INT-007)                   | provider-sim stays in Dev, Test, UAT and Demo                         |
