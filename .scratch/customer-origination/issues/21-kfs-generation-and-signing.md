# 21: Key facts statement generation and signature capture

**Requirements:** FR-ORG-040, FR-ORG-044, BR-ORG-005

**What to build:** For an approved application the system generates the KFS from approved terms in the borrower's chosen language, and the borrower signs it by wet signature with scanned upload, thumbprint image or on-device DFA signature with GPS and timestamp. Signing moves the application to kfs_signed; every signed document stores a SHA-256 hash and later changes create new versions.

**Blocked by:** #17 Approval matrix and approval decisions; #20 Versioned disclosure templates tied to lending policy; documents#01 Publish the documents contract; smss-loan-math#01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [ ] KFS contains loan amount, nominal rate, every fee, EAR including all fees, schedule with principal/interest/fees per instalment, total repayable, computation method, late penalty, recovery charges, collateral and security notice, complaint channels and BoT escalation, early repayment right
- [ ] Figures computed by smss-loan-math from approved terms and product version; money BigDecimal
- [ ] Language is the borrower's stored choice (sw or en) and the choice is stored on the document (BR-ORG-005)
- [ ] sign KFS (approved → kfs_signed) accepts wet-scan, thumbprint image or DFA on-device signature with GPS and timestamp; SHA-256 hash stored
- [ ] Any later change produces a new document version, never an overwrite
- [ ] Idempotency-Key on generate and sign; tests named after FR-ORG-040, FR-ORG-044
