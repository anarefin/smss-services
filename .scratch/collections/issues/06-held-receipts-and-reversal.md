# 06: Held receipts, supervisor decision and receipt reversal

**Requirements:** FR-COL-015

**What to build:** Receipts whose signature is invalid, that are disputed, or that await provider confirmation are held rather than validated; the loan keeps following its schedule. A supervisor approves (held → validated, emits PaymentReceived) or rejects with evidence (held → rejected) through an institution-iam approval task. A validated receipt can be reversed only after an approved reversal under maker-checker, never edited or deleted.

**Blocked by:** #05 Inbound mobile money and bank receipts routed by receiving account; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-COL-015: Given a receipt awaiting authentication or under dispute, when it is captured, then it is held, no PaymentReceived is emitted and the loan schedule is unaffected.
- [ ] Held receipts create an approval task via institution-iam (D-24); on institution.TaskDecided approve, the guard is re-checked and the receipt moves held → validated emitting PaymentReceived once; on reject (evidence required) held → rejected.
- [ ] payments.PaymentSettled for an awaiting-confirmation receipt releases it to validation; payments.PaymentReversed for a held one rejects it.
- [ ] Receipt reversal request requires `Idempotency-Key`, runs maker-checker (maker cannot approve), and on approval moves validated → reversed with a reversal record; the original receipt is never updated in place or deleted.
- [ ] Illegal transitions (e.g. reversing a held receipt) return problem+json with a stable code.
- [ ] Held items older than their SLA raise `exception.Raised`.
- [ ] Tests named after FR-COL-015 cover every §16.4 transition touched here; RLS test for any new table.
