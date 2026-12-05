# 08: Posting rules for collections and payment events

**Requirements:** None by ID (§11.3 core posting rules for cash, suspense and payment events; D-08)

**What to build:** Seed and test the posting rules for collections and payment-tracker events so cash and wallet movements land in the right clearing, suspense, custody and collateral accounts. Cash handover, custody shortage, bank deposits, unidentified receipts and suspense resolution or refund, overpayments, payout settlement on statement, payment reversal and cash collateral receipt or refund all post per §11.3.

**Blocked by:** #06 Posting failures held as pending postings; collections#01 Publish the collections contract (OpenAPI, event schemas, reporting view); payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] CashHandedOver: Dr branch cash (vault) / Cr officer cash in transit
- [ ] CustodyDifference shortage: Dr custody difference receivable (or expense per policy) / Cr officer cash in transit; the receivable-vs-expense choice comes from the rule engine (rule key and version recorded)
- [ ] BankDepositRecorded / bank deposit reconciled: Dr bank account / Cr branch cash or collection clearing
- [ ] ReceiptSuspended (unidentified): Dr bank/wallet / Cr suspense; SuspenseResolved and SuspenseRefunded clear suspense
- [ ] PaymentReceived to overpayment: Dr collection clearing / Cr overpayment liability
- [ ] PaymentSettled per purpose (payout settled on statement: Dr payout clearing – mobile money / Cr bank/wallet; cash payout at branch; refunds) and PaymentReversed reversing the linked journal
- [ ] Cash collateral received: Dr segregated collateral bank / Cr cash collateral liability; refunded: Dr cash collateral liability / Cr segregated collateral bank via payout clearing
- [ ] AttemptStateChanged is consumed without posting unless a rule says otherwise
- [ ] Each rule has a golden-vector test; replay of any event posts once
- [ ] Open question: which policy key decides custody shortage receivable vs expense (SPEC says "per policy")
