# collections – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Due lists, centre meetings, receipt channels (cash, mobile money, bank), cash custody and hand-over, follow-up, formal recovery; plus the dfa-sync server feature (sync protocol, receipt integrity, conflicts, lost devices).

---

## 10. Collections & Field Operations

Collections brings money in and follows up arrears. It owns receipts,
cash custody, hand-over records and follow-up and recovery cases, but
never the loan balance: it validates a payment once and hands it to Loan
Servicing. This is process B of WP2, with the DFA as its field channel.

### 10.1 Due lists and centre meetings

- **FR-COL-001** On LoanActivated and daily thereafter, Collections
  builds due lists by officer, centre, meeting date: member, loan,
  amount due today, arrears, total to clear arrears, payoff amount, last
  payment, flags (group default, restructured, death recorded, complaint
  open).

- **FR-COL-002** Due lists are pushed to the officer's DFA at each sync,
  covering the next 7 days **\[Default\]** of meetings.

- **FR-COL-003** Centre meeting record: date, start and end time, GPS,
  attendance per member (present, absent, excused), collections,
  financial education topic delivered (reg. 57), notes. Attendance feeds
  eligibility.

### 10.2 Receipt channels

| Channel                                            | Capture                                    | Identifies the loan by                                                                  | Settlement evidence                             |
|----------------------------------------------------|--------------------------------------------|-----------------------------------------------------------------------------------------|-------------------------------------------------|
| Field cash (DFA)                                   | Officer receipt on device; SMS to borrower | Selected member and loan                                                                | Receipt + later cash hand-over and bank deposit |
| Branch cash                                        | Cashier on web                             | Selected member and loan                                                                | Teller drawer movement                          |
| Mobile money (C2B paybill / lipa number)           | Provider callback and statement            | Account number entered by payer (loan number or member number) on the MFI's own paybill | Provider transaction ID                         |
| Bank deposit or transfer by borrower               | Bank statement import or bank API          | Reference on deposit; matching rules                                                    | Bank statement line                             |
| Mobile money pull (USSD push) initiated by officer | Hub request, provider callback             | Loan in request                                                                         | Provider transaction ID                         |

- **FR-COL-010** Every receipt has: receipt number (device-scoped:
  \<device_id\>-\<sequence\> for DFA; MFI-scoped for others), channel,
  provider transaction ID if any, payer phone, member, loan, amount,
  value date (date money was paid), capture date, captured by, device
  ID, GPS (DFA), status.

- **FR-COL-011** Incoming money is routed to an MFI by the receiving
  account (paybill or bank account registered to that MFI), never by a
  typed reference alone (WP2 §8). A payment to an unknown account goes
  to a platform exception queue, never to an MFI. Simulated payments to
  the reserved unknown paybill (19.4) exercise this route.

- **FR-COL-012** Deduplication: by provider transaction ID per provider;
  for DFA by receipt number + device ID. A duplicate is stored as
  duplicate, linked to the original, and never counted.

- **FR-COL-013** Validation: member and loan exist and belong to the
  MFI; loan is in a payable status; amount positive; value date not in
  the future and not before disbursement; DFA receipt signature valid
  (14.6). A valid receipt emits PaymentReceived exactly once.

- **FR-COL-014** Unidentified money (reference matches nothing): posted
  to suspense with an owner and ageing, never to income (process B, E2).
  Staff resolve by linking to a loan (maker-checker) or by refund.
  Suspense items older than 30 days **\[Default\]** escalate to the
  finance lead.

- **FR-COL-015** Receipts awaiting authentication or under dispute are
  held; the loan follows its schedule until resolved.

- **FR-COL-016** Borrower SMS receipt for every validated payment within
  2 minutes of validation **\[Default\]**: amount, loan, date, balance,
  next due, receipt number.

### 10.3 Cash custody and hand-over

Three records stay separate: the borrower's receipt, the officer's
custody of the cash, and the bank deposit (WP2 §4).

- **FR-COL-020** Each field receipt increases the officer's custody
  balance. The DFA shows custody total at all times.

- **FR-COL-021** Hand-over: officer hands cash to the branch cashier, or
  deposits to the MFI bank account or agent. Recorded with denomination
  count (branch) or deposit slip / agent reference, received by, time.
  Hand-over reduces custody.

- **FR-COL-022** A difference between receipts and cash handed over
  creates a custody exception against the officer, with amount, owner
  and ageing. It never touches any borrower's loan (process B, E3;
  process D, E4). Finance posts it to a staff-receivable or
  cash-shortage account per MFI policy.

- **FR-COL-023** Custody limit per officer (configurable, default TZS
  2,000,000 **\[Default\]**): the DFA warns at 80% and blocks new cash
  receipts above the limit until a hand-over is recorded.

- **FR-COL-024** Emits CashHandedOver to Finance; custody is cleared
  when the bank deposit reconciles.

### 10.4 Follow-up of overdue loans

- **FR-COL-030** InstalmentOverdue opens a follow-up case on the loan,
  assigned to the loan's officer, with the lending policy's follow-up
  steps as tasks (for example day 1 SMS reminder, day 3 call, day 7
  visit, day 14 supervisor visit **\[Default\]**; reg. 37(2)(m)).

- **FR-COL-031** Each contact is logged: type, date, time, who, outcome
  code (promise_to_pay, paid, unreachable, refused, dispute_raised,
  hardship), promise amount and date. Broken promises re-open the next
  step.

- **FR-COL-032** Conduct controls (reg. 56(2)(b)–(e); FCP abusive debt
  recovery): calls and visits only between 07:00 and 19:00 local time on
  working days **\[Default\]**; no contact with third parties other than
  registered guarantors; message templates approved and locked; free
  text in borrower SMS disabled. Attempts outside the window are blocked
  in the DFA and logged.

- **FR-COL-033** Routine due-date reminders are notifications, not
  collection steps.

- **FR-COL-034** A borrower's hardship report can trigger a restructure
  request to Loan Servicing.

### 10.5 Formal recovery

- **FR-COL-040** Recovery actions (demand letter, collateral seizure,
  guarantor demand, external collector, legal action) are locked until a
  14-day written notice has been issued and 14 days have passed
  (BR-COL-001). The notice is generated from an approved template in the
  borrower's language, delivered by hand (signed acknowledgement),
  registered post or SMS plus letter, and its delivery date starts the
  clock.

- **FR-COL-041** Until counsel answers LC-05, each MFI chooses one
  setting: issue the reg. 56 notice automatically when an instalment
  first falls overdue, or issue it when follow-up escalates to recovery.
  Default: issue at first overdue **\[Default\]**.

- **FR-COL-042** External debt collectors are registered with licence
  number (BR-COL-003); assigning a case to one shares only the fields
  the case needs, and logs the assignment. Collector payments recorded
  on their reports are still validated as receipts.

- **FR-COL-043** Recovery may only claim charges in the agreement
  (BR-COL-002). Recovery cost recharges require a matching agreement
  clause, otherwise the charge type is unavailable.

- **FR-COL-044** Collateral disposal follows FR-LSV-071; Collections
  drives the case and Loan Servicing records the collateral and
  proceeds.

### 14.5 Sync protocol

- **FR-DFA-020** Push first, then pull. Push sends an ordered batch of
  commands (create member, submit application, record receipt, log
  contact, hand-over), each with a client UUID (idempotency key), client
  timestamp, device sequence number, GPS, and payload. Max 200 commands
  or 5 MB per batch.

- **FR-DFA-021** The server (Collections service dfa-sync module)
  applies each command through the owning domain's API and returns
  per-command results: accepted, duplicate (already applied; returns
  original result), rejected (with reason code), held (needs supervisor
  review). The device marks accepted items final.

- **FR-DFA-022** Pull uses per-entity change cursors (server sequence
  numbers from the outbox); responses are delta sets with tombstones.
  Full resync only on new enrolment or cursor expiry (over 30 days).

- **FR-DFA-023** Sync works over 2G/EDGE: compressed (gzip), resumable
  photo uploads in 256 KB chunks, timeouts tolerant to 30 s latency.

- **FR-DFA-024** Background sync every 30 minutes when on network and
  battery above 15% **\[Default\]**, plus on app open and on demand.

### 14.6 Receipt integrity

- **FR-DFA-030** Receipt numbers are \<device_short_id\>-\<seq\> where
  seq is a gapless counter stored in the encrypted database. Gaps
  detected on the server raise an exception.

- **FR-DFA-031** Each receipt is signed on the device with the device
  private key over a canonical payload (receipt number, member, loan,
  amount, value date-time, GPS, officer). The server verifies the
  signature against the registered public key; an invalid signature
  makes the receipt held.

- **FR-DFA-032** The borrower gets proof at capture: printed receipt or,
  when the device has coverage, an SMS sent by the server after sync.
  Where neither is possible, the officer writes the receipt number in
  the member's passbook and the SMS follows on sync.

- **FR-DFA-033** An authenticated offline receipt is never discarded
  because the server record differs (process D, E3). Conflicts produce a
  supervisor task showing both versions; corrections happen in Loan
  Servicing under maker-checker.

### 14.7 Conflict rules

| Situation                                                   | Rule                                                                                           |
|-------------------------------------------------------------|------------------------------------------------------------------------------------------------|
| Receipt for a loan that closed or was transferred meanwhile | Accepted as money received; allocated by Loan Servicing (excess becomes overpayment liability) |
| Member edited on device and on server                       | Server field values win for identity fields; device changes become a review task               |
| Application submitted twice                                 | Client UUID deduplicates                                                                       |
| Meeting attendance captured by two devices                  | Union of present marks; conflicts to supervisor                                                |
| Follow-up contact on a loan already paid                    | Accepted as history; case closes on server                                                     |

### 14.8 Lost, stolen or damaged device (process D, E2)

- **FR-DFA-040** MFI admin or branch manager can block a device
  immediately from web; the device's token and key are revoked and, if
  it reconnects, it wipes itself after pushing any signed receipts for
  quarantine.

- **FR-DFA-041** Rebuild of unsynced receipts: the supervisor sees the
  device's last sync point, the gap in its receipt sequence, SMS
  confirmations, borrower receipt copies and cash handed over, and
  records rebuilt receipts with evidence. Each rebuilt receipt is
  maker-checker.

- **FR-DFA-042** If the original device later syncs, its receipts are
  matched to rebuilt ones by receipt number and device ID and never
  posted twice; differences go to the supervisor.

- **FR-DFA-043** Officer reassignment (process D, E1): centres move with
  history; if the old device is available its pending receipts sync
  first.

### 16.4 Receipt (Collections)

| From      | Trigger                                                    | To                                |
|-----------|------------------------------------------------------------|-----------------------------------|
| —         | captured                                                   | captured                          |
| captured  | validation passed                                          | validated (emits PaymentReceived) |
| captured  | duplicate detected                                         | duplicate                         |
| captured  | signature invalid, dispute, awaiting provider confirmation | held                              |
| held      | supervisor approves                                        | validated                         |
| held      | supervisor rejects with evidence                           | rejected                          |
| captured  | reference unmatched                                        | suspense                          |
| suspense  | linked to loan (maker-checker)                             | validated                         |
| suspense  | refunded                                                   | refunded                          |
| validated | reversal approved                                          | reversed                          |

### 16.5 Branch day, return, complaint (extract: rows for this package)

| Entity            | States in order                                                                                            | Key guards                                                                      |
|-------------------|------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------|
| Follow-up case    | open → promise_to_pay ↔ open → notice_issued → recovery_eligible → in_recovery → closed                    | Recovery only after notice + 14 days                                            |

### 17.2 Entities by schema (extract: rows for this package)

| Schema (service) | Entity                                                                | Key columns                                                                                                                                       |
|------------------|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| collections      | receipt                                                               | receipt_no, device_id, channel, provider_txn_id, amount, value_date, status, signature                                                            |
| collections      | custody_ledger, handover                                              | officer_id, amount, denomination jsonb, deposit_ref                                                                                               |
| collections      | followup_case, contact_log, recovery_notice, collector_assignment     | outcomes, promise, notice delivered_on, eligible_from                                                                                             |
| collections      | device, sync_batch, sync_command                                      | public_key, app_version, last_sync_at, client_uuid, result                                                                                        |
