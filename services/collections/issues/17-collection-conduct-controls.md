# 17: Collection conduct controls

**Requirements:** FR-COL-032

**What to build:** Follow-up contact respects reg. 56(2)(b)–(e) and the FCP rules on abusive debt recovery: calls and visits only in the allowed window on working days, no contact with third parties other than registered guarantors, only approved locked message templates, and no free text in borrower SMS. Attempts outside the rules are blocked and logged; contact with a borrower whose death is recorded is frozen (D-10).

**Blocked by:** #16 Overdue follow-up cases and contact logging; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-COL-032: a call or visit logged outside 07:00–19:00 local time or on a non-working day `[Default]` (rule-engine key + version) is rejected with a stable problem+json code and the attempt is logged.
- [ ] Contact with any person other than the borrower or a registered guarantor is rejected and logged.
- [ ] Borrower SMS uses only approved, locked templates (documents.TemplatePublished); a request carrying free text is rejected.
- [ ] Window and template parameters are included in the DFA pull so the device can block attempts offline; a pushed out-of-window contact is rejected with the same reason code.
- [ ] After loan.DeathRecorded, new contacts on the deceased borrower's loans are blocked.
- [ ] Open question: which calendar defines "working days" (MFI branch calendar from institution-iam, national public holidays, or a rule-engine list)? Not specified in SPEC/DECISIONS.
- [ ] Tests named after FR-COL-032.
