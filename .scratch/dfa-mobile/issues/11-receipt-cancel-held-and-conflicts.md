# 11: Receipt cancellation, held receipts and conflict visibility

**Requirements:** FR-DFA-033

**What to build:** Within 10 minutes [Default] of capture, the officer can cancel a receipt only with a supervisor PIN; the cancellation is a new signed command, never a deletion. Receipts that come back held (for example for an invalid signature) or in conflict with the server record stay on the device as authenticated records. They are shown as awaiting supervisor, because the server resolves the conflict through a supervisor task and Loan Servicing corrects it under maker-checker. The online mobile-money push request is offered from the receipt screen when there is coverage.

**Blocked by:** #10 Cash receipt with gapless number, device signature and printed proof

**Status:** ready-for-agent

- [ ] Cancel is offered only within the cancellation window (10 minutes [Default], from the rule snapshot with key and version) and only after a supervisor PIN; the original receipt and its number stay, and a signed cancellation command is queued.
- [ ] FR-DFA-033: an authenticated offline receipt is never discarded or changed on the device because the server record differs; held and conflicted receipts are listed with status "awaiting supervisor" and the server reason.
- [ ] Receipt sequence stays gapless across cancellations (cancelled receipts keep their numbers).
- [ ] Mobile-money push request is available only online and is blocked offline with a localised, rule-citing reason (FR-DFA-052 component).
- [ ] Open question: how is the supervisor PIN checked offline (a supervisor credential sealed on the officer's device, or online only)? The SPEC does not say.
- [ ] Open question: the API path for the mobile-money push request from the device is not in this package's contracts (see #01).
