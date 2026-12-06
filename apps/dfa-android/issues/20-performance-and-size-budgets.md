# 20: Performance and size budgets on a minimum-spec device

**Requirements:** FR-DFA-051

**What to build:** On a minimum-spec device (2 GB RAM, 16 GB storage, Android 10) carrying a 600-loan portfolio, the app meets its field speed targets: a receipt for a known member is captured and printed in under 20 seconds, and list screens load in under 1 second. The APK stays under 40 MB and local data for 600 loans, thumbnails included, stays under 300 MB.

**Blocked by:** #10 Cash receipt with gapless number, device signature and printed proof; #13 Centre meetings: due list, attendance, collections and education topic

**Status:** ready-for-agent

- [ ] FR-DFA-051: receipt capture to printed receipt for a known member takes under 20 s [Default] in an automated timing test on a minimum-spec device profile.
- [ ] FR-DFA-051: member, loan, due-list and overdue list screens load in under 1 s with a 600-loan portfolio.
- [ ] APK size under 40 MB, checked in CI.
- [ ] Local data for a 600-loan portfolio including thumbnails under 300 MB [Default], checked with a seeded fixture.
- [ ] Budgets that are [Default] values live in configuration, not code.
