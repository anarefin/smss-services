# provider-sim – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

| Method and path | Purpose |
|---|---|
| /sim/v1/… (full list in 19.5) | Simulator control and inspection; sim_operator role and test clients only; absent in production |

Base path: `/api/provider-sim/v1/...`. SRS §19.5 `/sim/v1/X` is served at `/api/provider-sim/v1/X` (§18.1); every `/sim/v1/*` reference in other packages means that path. The full control API, including the paths derived from SPEC.md, is published in `services/provider-sim/contracts/openapi.yaml` (CC-005).

## Published contract files (CC-005)

| File | Content |
|---|---|
| `contracts/common.yaml` | Shared components, defined once: `ProblemDetail`, `Money`, `SignedMoney` and the catalogue of problem codes the provider surfaces may answer (`source: chassis` or `provider-sim`); referenced by `openapi.yaml` and every `providers/*.yaml` |
| `contracts/openapi.yaml` | OpenAPI 3.1, base path `/api/provider-sim/v1`: the control and inspection API (every §19.5 path plus the derived SIM-006 paths below) and `POST /events`; problem-code catalogue in `components.x-problem-codes`, per-operation codes in `x-problem-codes` |
| `contracts/providers/nida.yaml` | SIM-NIDA, base `/providers/nida`: demographic and biometric verification (IdentityVerification) |
| `contracts/providers/crb.yaml` | SIM-CRB-A/B, base `/providers/crb/{profile}`: enquiry + PDF report, monthly data file with acceptance / rejection files, dispute resolution (CreditBureauEnquiry, CreditBureauFile) |
| `contracts/providers/mm.yaml` | SIM-MM, base `/providers/mm/{profile}` for sim-mpesa, sim-mixx, sim-airtel, sim-halopesa, sim-azampesa: B2C payout, status query, name lookup, USSD push, daily wallet statement (Payout, Collection, AccountNameLookup, StatementFetch); per-profile finality rules (SIM-010) in `components.x-finality-profiles`, provider result codes in `components.x-result-codes` |
| `contracts/providers/bank.yaml` | SIM-BANK, base `/providers/bank/{profile}`: credit transfer with value date incl. TIPS route, payment status, MT940 / CSV / JSON statement (Payout, Collection, StatementFetch); settlement per profile in `components.x-bank-profiles` |
| `contracts/providers/sms.yaml` | SIM-SMS, base `/providers/sms`: send with sender-ID and 2-segment checks, status (Sms) |
| `contracts/providers/email.yaml` | SIM-EMAIL: SMTP capture endpoint (`x-smtp`, no HTTP paths); captured mail is read through the control API (Email) |
| `contracts/providers/bot.yaml` | SIM-BOT, base `/providers/bot`: return submission and status (RegulatorySubmission) |
| `contracts/providers/fiu.yaml` | SIM-FIU, base `/providers/fiu`: STR submission and status (FiuSubmission) |
| `contracts/providers/ins.yaml` | SIM-INS, base `/providers/ins`: bordereau, claim notification and status (Insurance) |
| `contracts/providers/lists.yaml` | SIM-LIST, base `/providers/lists`: lists and versions (ScreeningLists) |
| `contracts/callbacks/*.json` + `README.md` | JSON Schema 2020-12 of the 16 callbacks provider-sim sends to the hub; delivery headers and HMAC-SHA256 signing per (MFI, profile) |
| `contracts/formats/` + `README.md` | SIM-011 interim formats, versioned: `bot-returns/1.0.0` (OI-04), `crb-monthly-file/1.0.0` with acceptance and rejection files (OI-12), `str-goaml/1.0.0` XSD (OI-14); version identifier rule and the OI-25 switch (new schema version) |
| `contracts/reporting-view.yaml` | Declares that provider-sim contributes no reporting columns, with the reason (D-09) |

### Control and inspection endpoints (CC-005)

All under `/api/provider-sim/v1`, callers `sim_operator` (role) and the `test-automation` client only; provider-sim is absent in production. Every state-changing POST and PATCH requires `Idempotency-Key`; errors are RFC 9457 problem+json with stable codes; lists are cursor-paginated (`?limit&cursor`, max 500, `{items, next_cursor}`); Tenancy: every MFI-scoped operation takes the `mfi` query parameter (`components.parameters.Mfi`); sim_operator users and the test-automation client are platform-level callers and may address any MFI; a caller whose token carries `mfi_id` must name that MFI, otherwise `404 MFI_SCOPE_MISMATCH` (other tenants are not disclosed, institution-iam precedent); the tenant is never taken from a body. The four DELETEs (`/rules`, `/rules/{ruleId}`, `/overrides/{overrideId}`, `/outages/{outageId}`) are naturally idempotent and take no Idempotency-Key (§18.1 covers POST and PATCH). "Operation not supported" is one code everywhere, `SIM_OPERATION_NOT_SUPPORTED` (422 in the control API, 501 on the provider surfaces). Every action is audited.

| Area | Endpoints (§19.5 rows in bold) |
|---|---|
| Scenario rules (SIM-003) | **GET, POST, DELETE /rules**; GET, PATCH (If-Match), DELETE /rules/{ruleId} |
| Overrides | **POST /overrides**; GET /overrides; GET, DELETE /overrides/{overrideId} |
| Outages (SIM-004) | **POST /outages**, **DELETE /outages/{outageId}**; GET /outages, GET /outages/{outageId} |
| Inbound triggers (SIM-006) | **POST /mm/{profile}/c2b-payments**, **POST /mm/{profile}/reversals**, **POST /bank/{profile}/credits**, **POST /bank/{profile}/bounces**, **POST /bot/complaint-referrals**, **POST /crb/{profile}/disputes**, each with a GET listing |
| Statements and files | **GET /statements/{profile}/{account}?date=** (JSON, CSV, MT940); GET /statements; GET /bot/inbox/{id}/file, /fiu/inbox/{id}/file, /crb/{profile}/inbox/{id}/files/{submitted,acceptance,rejection}, /email/outbox/{id}/raw |
| Outboxes and inboxes | **GET /sms/outbox**, **GET /email/outbox**, **GET /bot/inbox**, **GET /fiu/inbox**, **GET /crb/{profile}/inbox**, each with an item read; GET /crb/{profile}/enquiries |
| Insurer | **POST /ins/claims/{id}/decision**; GET /ins/claims, /ins/claims/{id}, /ins/bordereaux |
| Screening lists | **POST /lists/{list}/publish**; GET /lists, /lists/{list}/versions |
| Clock (SIM-007) | **POST /clock/advance**; GET /clock |
| State | **POST /reset?mfi=**; GET /state?mfi= (state view per MFI) |
| Profiles and logs | GET /profiles, /profiles/{profile} (finality rules, SIM-010); GET /callbacks, /callbacks/{id} (callback delivery log); GET /requests (provider-facing calls and the rule or override that decided each) |
| Event inbox | POST /events (smss-chassis EventsEndpoint, cdc-relay only) |

### Provider-facing surfaces (CC-005)

Called only by integration-hub (client-credentials JWT plus the per-MFI simulator credential in `X-Sim-Api-Key`, SIM-001). The models are provider-shaped (provider field names, provider reason codes, provider transaction ids), not the hub's port model, so the hub's adapters do real mapping to the INT-001 ports and the outcome taxonomy; mapping guidance is in each operation's description. Business outcomes are 2xx bodies or callbacks with provider codes; transport refusals are problem+json. Every POST requires `Idempotency-Key`. The §19.4 default triggers are listed on the operations they shape.

SIM-MM finality rules (SIM-010, configuration [Default]):

| Profile | Final callback | Interim callback | Callback is evidence | Status query | Reversal window | Settlement lag | Statement cut-off (EAT) |
|---|---|---|---|---|---|---|---|
| sim-mpesa | ResultCode 0 / non-zero | no | yes | available | 24 h | T+0 | 00:00 |
| sim-mixx | second callback (ResultType 0) | yes (Pending) | yes | after 60 s | 72 h | T+1 | 00:00 |
| sim-airtel | ResultCode 0 / non-zero | no | yes | available | 6 h | T+0 | 18:00 |
| sim-halopesa | none (callback provisional) | no | no | available | 7 days | T+1 | 00:00 |
| sim-azampesa | ResultCode 0 / non-zero | no | yes | not available | 48 h | T+2 | 21:00 |

On a profile without a status query the seeded §19.4 payout triggers settle from the statement instead (table in `providers/mm.yaml` and `openapi.yaml` info): 903 succeeded and settled by the next wallet statement; 904 failed, no statement line; 907 callback held until after the statement containing the payout is available; 910 unsigned callback rejected by the hub, settled by the statement. No seeded rule resolves to `SIM_OPERATION_NOT_SUPPORTED`.

**For integration-hub (callback dedupe).** Callbacks are provider-shaped and carry no SMSS `Idempotency-Key`. Each delivery has its own `X-Sim-Delivery-Id`; a duplicate callback (§19.4 906) is a new delivery with the same body and provider transaction id. The hub's callback intake must not run the chassis IdempotencyFilter on these deliveries and must deduplicate on the provider transaction id (`TransactionID`, `TransID`, `bankReference` / `entryReference`, `messageId`, …). Every success callback carries the provider transaction id and the value date.

## Events this package publishes

None in the §18.4 catalogue, and no event schema of its own (CC-005). provider-sim publishes only the events every service publishes, with the schemas their owners define (referenced, never redefined): `exception.Raised` / `exception.Resolved` (`libs/smss-chassis/contracts/events/ExceptionRaised.json`, `ExceptionResolved.json`, D-04), `platform.UsageReported` (`libs/smss-chassis/contracts/events/UsageReported.json`, D-23; meters such as simulated provider calls per profile) and audit records through the smss-chassis audit writer (`services/audit/contracts/events/AuditRecord.json`, CC-004, D-03), all in the §18.3 envelope `libs/smss-chassis/contracts/events/EventEnvelope.json`.

## Events this package consumes

None in the §18.4 catalogue. `exceptions.StatusChanged` (D-04) for exceptions provider-sim raised, on `POST /events`; its schema is exceptions-recon's to publish (CR #4).

## Synchronous dependencies (calls out)

- integration-hub callback endpoint only (SIM-001)

## Contract additions from DECISIONS.md (binding)


### Events you now also publish

| Event | Consumers | Key payload | Decision |
|---|---|---|---|
| exception.Raised / exception.Resolved | exceptions-recon | type, severity, source service and record, owner role, SLA | D-04 |
| platform.UsageReported | institution-iam | mfi, meter, quantity, date, tariff profile | D-23 |
| audit record (audit_outbox) | audit | actor, action, entity, before/after, IP/device | D-03 |

### Events you now also consume

| Event | Producer | Key payload | Decision |
|---|---|---|---|
| exceptions.StatusChanged | exceptions-recon | for exceptions you raised | D-04 |

### Every service (D-03, D-04, D-09, D-14, D-23)

- Write audit records to `audit_outbox` through the smss-chassis audit library in the same transaction as each change.
- Raise and resolve exceptions with `exception.Raised` / `exception.Resolved`.
- Publish a daily `platform.UsageReported` for the meters you own.
- Publish `services/provider-sim/contracts/reporting-view.yaml` (stable column list for the reporting projector) and keep it backward-compatible.
- Accept only service-to-service calls carrying a Keycloak client-credentials JWT; call others the same way.

## Open items (CC-005)

Recorded here, not solved; each needs a decision or another package's contract. Every **[Default]** in the contract files is a configuration parameter of provider-sim, not a hard-coded value.

- **Simulator credential provisioning (provider-sim#02, integration-hub#03).** The per-MFI, per-profile credential the hub presents in `X-Sim-Api-Key` is generated at onboarding stage 2 (FR-PLT-040). Open: how provider-sim learns it (shared Vault path, onboarding call, or hub-side registration), given SIM-001 lets provider-sim call only the hub. The contract fixes only the header and the `X-Sim-Credential-Id` sent back on callbacks.
- **HMAC secret sharing (provider-sim#06).** Callbacks are signed `X-Sim-Signature: sha256=<hex HMAC-SHA256(secret(mfi, profile), X-Sim-Timestamp + "." + body)>` (`contracts/callbacks/README.md`). Open: how the per-profile secret is shared between provider-sim and integration-hub (Vault path, onboarding).
- **Clock propagation (provider-sim#07, smss-chassis#11).** `POST /clock/advance` moves simulated time for the environment. Open: how the chassis clock in other services obtains it (pull from provider-sim, pushed offset, or shared infrastructure store); must be agreed with smss-chassis. The callback timestamp window assumes both sides see the same simulated time.
- **CR #6 (joint with smss-chassis).** provider-sim's part is answered: when `SMSS_SIMULATED_TIME_ENABLED` is `false` (UAT, pre-production) `POST /clock/advance` is refused with `409 SIM_CLOCK_FROZEN` and nothing changes; a backwards or zero advance is `422 SIM_CLOCK_BACKWARDS`. The CR row stays OPEN until smss-chassis answers its part (chassis clock stays on real time); this branch does not change it.
- **Hub callback endpoint.** integration-hub#01 has not published its contract; the callback URL per binding, the hub's answer codes and its timestamp tolerance (300 s [Default] assumed here) are the hub's to publish. A difference changes this contract by a later CC.
- **Clock access for test automation.** SIM-007 / OI-26 allow only the sim_operator role to advance time, and qa-e2e (D-19) advances time through the `test-automation` client; the contract assumes that client's service account carries the sim_operator realm role. Needs confirmation by institution-iam (Keycloak realm) and the product owner.
- **Interim formats (SIM-011, OI-04, OI-12, OI-14, OI-25).** The structures in `contracts/formats/` are SMSS proposals until BoT, the bureaux and the FIU issue specifications; the BoT return file is a JSON structure carrying template-defined sheet / line / column codes (FR-CMP-003), the CRB file is JSON and the STR is goAML-style XML. Content (reg. 35(6) borrower fields, STR indicators) needs review by compliance-reporting and aml when they adopt CC-005.
- **Bank profiles and list ids.** Seeded bank profiles `sim-bank-a`, `sim-bank-b` and list ids `un-consolidated`, `fiu-designations`, `pep-tz` are [Default] configuration; real bank names are not used.
- **BoT return templates for SIM-BOT (FR-CMP-003).** `formats/bot-returns/1.0.0/bot-return.schema.json` carries `header.returnCode` and `header.templateVersion`, and SIM-BOT checks that the template version is one it holds (rejection `TEMPLATE_UNKNOWN`). Open: how SIM-BOT obtains compliance-reporting's return templates (templates are data owned by compliance-reporting; SIM-001 forbids provider-sim reading another schema or calling anything but the hub), e.g. templates published as contract files, seeded from the same repository files, or loaded through the console. Until decided, SIM-BOT validates structure only and accepts any templateVersion it is seeded with.
- **Screen map (G8).** The derived listing endpoints follow SPEC.md SIM-006 and web-workspace#23; web-workspace#01 has not published its screen map. Screens that need more get them by a change request and a later CC.
