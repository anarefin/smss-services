# 25: Accessibility, browser support and 1 Mbps performance budgets

**Requirements:** NFR-USE-002, NFR-USE-003, NFR-PERF-001

**What to build:** The workspace works in current Chrome, Edge and Firefox at 1366×768 and on 10-inch tablets, and meets WCAG 2.2 AA on staff screens. It stays usable on 1 Mbps branch links: page weight is under 1 MB after first load, single-record screens respond under 1.5 s p95 and lists under 2 s. These budgets are enforced as CI gates across every screen built so far.

**Blocked by:** #05 Member and group workspace; #09 Loan account view, payoff quote and statements; #11 Branch day and cashier desk

**Status:** ready-for-agent

- [ ] NFR-USE-002: automated accessibility checks (WCAG 2.2 AA) run on every screen in CI with zero violations; keyboard-only navigation works on every capture flow.
- [ ] NFR-USE-002: end-to-end smoke runs in Chrome, Edge and Firefox at 1366×768 and at a 10-inch tablet viewport.
- [ ] NFR-USE-003: page weight after first load is under 1 MB per screen, measured in CI on a throttled 1 Mbps profile; route-level code splitting keeps the first load within budget.
- [ ] NFR-PERF-001: p95 under 1.5 s for single-record screens and under 2 s for lists, measured on the Compose stack.
