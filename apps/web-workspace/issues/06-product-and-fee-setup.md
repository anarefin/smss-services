# 06: Product and fee setup (MFI admin)

**Requirements:** UI for FR-MEM-030, FR-MEM-031, FR-MEM-032, FR-MEM-033

**What to build:** An MFI admin defines fees and loan products, submits a product for activation, and a second admin approves it. Changing a live product creates a new version instead of editing it. The admin can also produce the quarterly price publication. Values limited by regulation show the rule-engine limit and its version, and are never hard-coded in the UI.

**Blocked by:** #02 BFF and SPA skeleton: sign-in, role-aware shell, bilingual formats; #04 Single task inbox with SLA, priority, delegation and decide; customer-origination#01 Publish the customer-origination contract

**Status:** ready-for-agent

- [ ] Fee and product forms follow the customer-origination contract; regulatory limits are shown from the server response with rule key and version.
- [ ] Activation is maker-checker by two MFI admins; the maker cannot approve (SOD_VIOLATION shown).
- [ ] Editing a live product creates a new version; the version history is visible and read-only.
- [ ] Price publication can be generated and downloaded; the download is an audited export (#03).
