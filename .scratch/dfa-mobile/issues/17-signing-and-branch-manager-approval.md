# 17: KFS and agreement signing, guarantor disclosure and branch-manager approval

**Requirements:** §14.3 Signing and Approvals modules (no requirement ID)

**What to build:** For an approved application, the officer shows the key facts statement on screen in the borrower's chosen language and captures the borrower's signature. Only after that can they show and sign the agreement, and then capture each guarantor's disclosure signature. Every signature is captured on the device with GPS and timestamp. A branch manager can approve an application within their limit from the DFA, online only.

**Blocked by:** #16 Loan application, appraisal and capacity calculator; customer-origination#01 Publish the customer-origination contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] KFS is shown in the borrower's chosen language (English or Kiswahili) and must be signed before the agreement can be opened; the agreement must be signed before the flow completes.
- [ ] Guarantor disclosure signature is captured for every guarantor.
- [ ] On-device signatures store GPS and timestamp and are queued as commands with client UUID; the server stores the SHA-256 hash (customer-origination FR-ORG-044).
- [ ] Branch-manager approval is available only online and only within the manager's limit; offline or over the limit it is blocked with a localised reason; the maker of the application can never approve it (SOD_VIOLATION shown in the user's language).
- [ ] Open question: how the approved KFS and agreement reach the device for offline signing (pulled as documents, or rendered on the device from templates) is not defined.
- [ ] Open question: the call path for DFA branch-manager approval (institution-iam task decide or customer-origination approve) is not in this package's contracts (see #01).
