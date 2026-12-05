# 02: Android app skeleton with encrypted local store and field-ready UI kit

**Requirements:** FR-DFA-011, FR-DFA-050

**What to build:** A field officer can install the app on an Android 10+ device and open a bilingual (Kiswahili/English) shell with Home and Sync placeholders. All local data sits in an encrypted database whose key is wrapped by an Android Keystore key, and photos are stored encrypted. The shared UI kit that every later capture flow must use is in place: one-handed layouts, 48 dp touch targets, a high-contrast outdoor mode and a numeric amount keypad with thousand separators. This is the thin, demoable base for every later ticket.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] Separate Android Gradle build (D-15) targeting API 29+; app builds and runs its unit and instrumented test suites in CI.
- [ ] FR-DFA-011: the local database is encrypted at rest (AES-256) with a key wrapped by the Keystore key; a test shows the database file is unreadable without the unwrapped key.
- [ ] FR-DFA-011: photos are stored encrypted; thumbnails are produced only after upload confirmation (the confirmation hook exists and is tested with a stub).
- [ ] FR-DFA-050: UI kit components enforce 48 dp minimum touch targets, a high-contrast theme switchable by the user, and a numeric keypad for amounts showing thousand separators and "TZS"; component tests check each.
- [ ] All strings externalised in Kiswahili and English, switchable per user without restart; a test fails on any hard-coded user-visible string.
- [ ] Dates shown DD/MM/YYYY, times in EAT, amounts held as exact decimals (never floating point) and shown in whole shillings.
- [ ] Tests named after requirement IDs (FR_DFA_011_..., FR_DFA_050_...).
