# 07: Background sync over weak networks with resumable photo upload

**Requirements:** FR-DFA-023, FR-DFA-024

**What to build:** Sync works over 2G/EDGE: payloads are gzip-compressed, timeouts tolerate 30 s latency, and photos upload in resumable 256 KB chunks that continue where they stopped. Sync also runs in the background every 30 minutes when the device is on a network and the battery is above 15%, as well as on app open and on demand.

**Blocked by:** #05 Sync tracer: push commands, then pull deltas

**Status:** ready-for-agent

- [ ] FR-DFA-023: request and response bodies are gzip-compressed; network timeouts allow at least 30 s latency; a test on a throttled 2G/EDGE profile completes a 200-command sync.
- [ ] FR-DFA-023: photos upload in 256 KB chunks; an upload cut off at chunk N resumes at chunk N after reconnect with no duplicate chunk stored.
- [ ] FR-DFA-023: thumbnails are kept only after upload confirmation (FR-DFA-011 hook from #02).
- [ ] FR-DFA-024: background sync runs every 30 minutes when on network and battery is above 15%, plus on app open and on demand. The interval and battery threshold are [Default] values read from the rule snapshot (rule key and version recorded), not hard-coded.
- [ ] Background and manual sync never run at the same time; the second request joins the running one.
