# 20: Bulk import of opening trial balance and bank accounts

**Requirements:** None by ID (D-18)

**What to build:** migration-service promotes an MFI's opening trial balance and bank accounts into finance through POST /imports/{entity}?mode=dry-run|commit. Dry-run validates and reports every error without writing anything. Commit posts the opening balances as one balanced, maker-checked opening journal and registers the bank accounts.

**Blocked by:** #03 Chart of accounts template and control accounts; #10 Statement import and auto-matching

**Status:** ready-for-agent

- [ ] Dry-run returns a per-row validation report and writes nothing
- [ ] Commit (Idempotency-Key) posts an opening journal that balances and maps every row to an existing account; an unbalanced or unmapped file is refused with problem+json
- [ ] Commit of bank accounts creates them with their mapping for statement import
- [ ] Replaying a commit creates nothing new; audit record written
