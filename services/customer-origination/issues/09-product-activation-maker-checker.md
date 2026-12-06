# 09: Product version activation with EAR preview

**Requirements:** FR-MEM-031

**What to build:** A draft product version is submitted for activation and approved by two MFI admins through maker-checker; the approval screen shows the effective annual rate for a sample loan computed by smss-loan-math. On activation the version becomes the one in force and customer.ProductVersionApproved is emitted for loan-servicing, finance and collections.

**Blocked by:** #08 Loan products, versions and fee definitions; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view); smss-loan-math#01 Published versioned artifact – public calculation API surface, money/rounding conventions and golden-vector bundle format

**Status:** ready-for-agent

- [ ] Activation request creates an institution-iam approval task requiring two MFI admin approvers, neither the maker; activation happens only on institution.TaskDecided and the guard is re-checked
- [ ] EAR for a sample loan (all fees included, per §15.6) computed with smss-loan-math and stored with the version
- [ ] On activation the version's in-force date is set; status and customer.ProductVersionApproved outbox row saved in one transaction
- [ ] A loan is tied to the version in force on its approval date
- [ ] Tests named after FR-MEM-031
