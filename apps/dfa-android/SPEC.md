# dfa-mobile – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Offline-first Kotlin/Compose field app: enrolment and PIN/biometric sign-in, encrypted local portfolio, member/application/signing/meeting/receipt/custody/follow-up flows, signed receipts, push-then-pull sync.

---

## 14. Digital Field Application (DFA)

The DFA is an offline-first Android app for field officers and branch
managers. It captures member, application, meeting, receipt and
follow-up work in the field, works for up to 7 days without coverage
**\[Default\]**, and syncs when back online. It is a channel: every
record it captures is validated and owned by a domain service on sync.

### 14.1 Platform and device

| Item           | Requirement                                                                                                     |
|----------------|-----------------------------------------------------------------------------------------------------------------|
| OS             | Android 10 (API 29) or later                                                                                    |
| Minimum device | 2 GB RAM, 16 GB storage, GPS, rear camera 8 MP, 5-inch screen                                                   |
| Build          | Kotlin, Jetpack Compose, Room over SQLCipher (AES-256), WorkManager for background sync                         |
| Languages      | Kiswahili and English, switchable per user; all strings externalised                                            |
| Distribution   | Managed Google Play or MDM (Android Enterprise work profile); sideload disabled in production                   |
| Peripherals    | Optional Bluetooth thermal receipt printer (58 mm, ESC/POS); optional fingerprint reader for thumbprint capture |
| Size budget    | APK under 40 MB; local data for a portfolio of 600 loans under 300 MB including thumbnails **\[Default\]**      |

### 14.2 Enrolment and sign-in

- **FR-DFA-001** Device enrolment: MFI admin generates a one-time
  enrolment code; the officer signs in online once with username,
  password and MFA; the app generates a hardware-backed key pair
  (Android Keystore, StrongBox where available) and registers the public
  key, device ID, model, OS version and app version. The device is bound
  to that user and MFI.

- **FR-DFA-002** Daily sign-in offline with a 6-digit PIN or device
  biometric, verified against a locally sealed credential. Online token
  refresh whenever coverage exists. Five wrong PINs wipe all local data
  except unsynced signed items and require online sign-in; unsynced
  receipts are kept encrypted until synced by a supervisor-authorised
  session.

- **FR-DFA-003** Offline grace: if the device has not synced for 7 days
  **\[Default\]**, capture is blocked except viewing and sync.

- ~~**FR-DFA-004**~~ **Deferred by D-26 – do not implement.** Root or emulator detection (Play Integrity API): a
  failed check blocks sign-in and alerts the MFI admin.

- **FR-DFA-005** Minimum app version enforced at sync; older versions
  must update before pushing data.

### 14.3 Functional modules

| Module             | Functions                                                                                                                                    | Owning domain on sync  |
|--------------------|----------------------------------------------------------------------------------------------------------------------------------------------|------------------------|
| Home               | Today's meetings, tasks, custody total, sync status, alerts                                                                                  | —                      |
| Members            | Register individual, add to group, capture ID and photos, NIDA verify when online, consents with signature                                   | Member & Product       |
| Groups and centres | Form group, record training sessions, recognise group, edit meeting schedule (request)                                                       | Member & Product       |
| Applications       | New loan application, guarantors, collateral, business appraisal with photos and GPS, CRB enquiry when online, capacity calculator           | Origination & Approval |
| Approvals          | Branch-manager approval within limit (online only)                                                                                           | Origination & Approval |
| Signing            | Show KFS on screen in chosen language, capture borrower signature, then agreement signature; guarantor disclosure signature                  | Origination & Approval |
| Meetings           | Due list per centre, attendance, collections, education topic                                                                                | Collections            |
| Receipts           | Cash receipt, mobile money push request (online), print or SMS receipt, cancel receipt within 10 minutes with supervisor PIN **\[Default\]** | Collections            |
| Custody            | Running custody, hand-over to cashier or bank deposit with slip photo                                                                        | Collections            |
| Follow-up          | Overdue list, call and visit logging with outcome codes, promises to pay, hardship report                                                    | Collections            |
| Loan view          | Schedule, balance, arrears, payoff quote (from last sync, dated)                                                                             | Loan Servicing (read)  |
| Complaints         | Capture complaint, issue acknowledgement number                                                                                              | Compliance             |
| Sync               | Manual sync, last sync time, pending item counts, error list                                                                                 | —                      |

### 14.4 Local data

- **FR-DFA-010** The device holds only the officer's portfolio: assigned
  centres, members, active loans and their schedules, due lists for the
  next 7 days, open follow-up cases, product and fee definitions,
  templates, picklists, rule snapshot. Branch managers hold their
  branch.

- **FR-DFA-011** All local data encrypted at rest with a key wrapped by
  the Keystore key. Photos stored encrypted; thumbnails only after
  upload confirmation.

- **FR-DFA-012** Data of a centre transferred away is purged at next
  sync after its pending items are pushed.

### 14.9 Usability and performance

- **FR-DFA-050** Every capture flow works with one hand, large touch
  targets (48 dp), high-contrast mode for outdoor use, and numeric
  keypads for amounts with thousand separators.

- **FR-DFA-051** Receipt capture to printed receipt in under 20 seconds
  for a known member **\[Default\]**; list screens load under 1 s for
  600 loans.

- **FR-DFA-052** Every screen that blocks an action shows the reason in
  the user's language, citing the rule (for example "Notice period not
  complete: recovery allowed from 18 Dec").

### 14.5 Sync protocol

> **Reference copy.** Owned and implemented by `collections`. Included here because this package must conform to it. Do not implement the server side here.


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

> **Reference copy.** Owned and implemented by `collections`. Included here because this package must conform to it. Do not implement the server side here.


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

> **Reference copy.** Owned and implemented by `collections`. Included here because this package must conform to it. Do not implement the server side here.


| Situation                                                   | Rule                                                                                           |
|-------------------------------------------------------------|------------------------------------------------------------------------------------------------|
| Receipt for a loan that closed or was transferred meanwhile | Accepted as money received; allocated by Loan Servicing (excess becomes overpayment liability) |
| Member edited on device and on server                       | Server field values win for identity fields; device changes become a review task               |
| Application submitted twice                                 | Client UUID deduplicates                                                                       |
| Meeting attendance captured by two devices                  | Union of present marks; conflicts to supervisor                                                |
| Follow-up contact on a loan already paid                    | Accepted as history; case closes on server                                                     |

### 14.8 Lost, stolen or damaged device (process D, E2)

> **Reference copy.** Owned and implemented by `collections`. Included here because this package must conform to it. Do not implement the server side here.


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

## 15. Calculation specifications

> **Reference copy.** Owned and implemented by `smss-loan-math`. Included here because this package must conform to it. Do not implement the server side here.


All money is held as integer TZS (no decimal minor unit in practice;
stored as NUMERIC(18,2) for safety, rounded half-up to whole shillings
at every posted amount). Rates are held as NUMERIC(9,6) annual decimals.
All calculations live in one shared, versioned Java library
(smss-loan-math) used by Loan Servicing, Origination (quotes and KFS)
and the DFA (Kotlin port with shared test vectors). Every calculation
has golden test vectors that must match to the shilling.
