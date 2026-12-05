# 01: First published chassis artifact (0.1.0) with the public API surface and contract registry skeleton

**Requirements:** None in SPEC.md (D-16 foundation: public API surface)

**What to build:** Publish version 0.1.0 of the chassis libraries to the Compose Maven repository with the full public API surface every service will code against – tenant context, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, usage reporting and service-to-service auth – so Wave 1 and Wave 2 agents can compile against stable signatures while implementations land. Also lay down the contract registry skeleton and publish the event envelope, exception event and usage event JSON Schemas.

**Blocked by:** platform-compose#01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository

**Status:** ready-for-agent

- [ ] Artifacts are published under the chassis coordinates with a semantic version; a sample service resolves 0.1.0 by coordinates, never as a project dependency (D-16).
  Version 0.1.0 under `com.smss:smss-chassis` with sample-consumer resolution is tested (SampleConsumerTest); the upload to Reposilite (`./gradlew :libs:smss-chassis:publish -PsmssRepoUser=… -PsmssRepoPassword=…`) is not done yet: a release should be published from the merged branch, with Reposilite running.
- [x] Public API documentation lists each capability, its entry points and its stability level; unimplemented parts fail loudly rather than silently doing nothing.
- [x] The contracts registry layout and its OpenAPI / JSON Schema lint are in place.
- [x] JSON Schemas are published for the §18.3 event envelope (field names unchanged, D-30), exception.Raised / exception.Resolved (D-04) and platform.UsageReported (D-23).
- [x] A changelog and upgrade notes exist; breaking API changes require a major version.
