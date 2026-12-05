# 05: Signed callback intake, stored raw and processed asynchronously

**Requirements:** INT-004

**What to build:** Simulators deliver callbacks to the hub's callback endpoint. The hub checks the HMAC-SHA256 signature for the provider profile and the per-profile source allow-list, routes the callback to the MFI by receiving account or shortcode, stores it raw before any processing, acknowledges within the profile's deadline and hands it to asynchronous processing. The same checks will apply to a live provider.

**Blocked by:** #03 Per-MFI adapter binding with credentials in Vault; provider-sim#01 Publish the provider-sim contract (control API, simulated provider surfaces, interim formats)

**Status:** ready-for-agent

- [ ] INT-004: a callback with a missing or invalid HMAC-SHA256 signature for its profile is rejected, logged and stored as rejected; it is never processed (covers SIM-MM trigger 910)
- [ ] INT-004: a callback from a source not on the profile's allow-list is rejected and logged
- [ ] INT-004: malformed callbacks are rejected and logged without crashing intake
- [ ] INT-004: the raw callback is persisted before any processing; acknowledgement is returned within the profile's configured deadline regardless of downstream processing time
- [ ] INT-004: routing to the MFI uses the receiving account or shortcode; processing runs asynchronously
- [ ] Raw callback store is append-only, carries mfi_id once routed, has RLS and an RLS test
- [ ] Tests named after INT-004
