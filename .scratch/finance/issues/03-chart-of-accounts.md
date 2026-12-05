# 03: Chart of accounts template and control accounts

**Requirements:** FR-FIN-001, FR-FIN-002

**What to build:** Each MFI starts with the Tier 2 chart-of-accounts template. It has a 4-level hierarchy, NNNN-NN codes, and all mandatory control accounts. A finance lead can view the chart and add sub-accounts but cannot delete template control accounts. Every account carries its type, normal balance, branch-dimension flag, control-account flag and regulatory mapping code.

**Blocked by:** #02 Service skeleton on smss-chassis

**Status:** ready-for-agent

- [ ] Flyway creates the GL account table (code, type, normal balance, hierarchy level/parent, branch-dimension flag, control flag, bot_mapping_code); `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-001: Given a new MFI, when the template is applied, then accounts exist across assets, liabilities, equity, income and expense in a 4-level hierarchy with codes matching NNNN-NN
- [ ] FR-FIN-001: Given a template control account, when an MFI user tries to delete it, then the request is refused with problem+json (stable code)
- [ ] FR-FIN-001: Given an MFI adds a sub-account under a template account, when saved (with Idempotency-Key), then it inherits type and normal balance and has a unique NNNN-NN code within the MFI
- [ ] FR-FIN-002: The template contains every mandatory control account: loans receivable by class (current, especially mentioned, substandard, doubtful, loss), housing loans receivable, interest receivable, fees receivable, loan loss provision, written-off loans (memorandum), cash collateral liability, compulsory savings liability, overpayment liability, segregated collateral bank account, suspense, officer cash in transit, custody difference receivable, payout clearing per channel, collection clearing per channel
- [ ] Account changes write an audit record via audit_outbox in the same transaction
- [ ] Tests named after FR-FIN-001 and FR-FIN-002; ≥90 % line coverage on the service package
- [ ] Open question: BoT regulatory mapping codes are pending OI-04; mapping code is nullable/pending until templates arrive
