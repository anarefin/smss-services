// smss-chassis – Versioned chassis libraries (D-16): tenant context + RLS, outbox/inbox, idempotency, problem+json, Money, clock, field encryption/masking, event envelope, audit outbox, exception events, usage reporting, service-to-service JWT.
// Publish: ./gradlew :libs:smss-chassis:publish  (to the Reposilite in deploy/docker-compose.yml)
plugins {
    id("smss.library")
}

version = "0.1.0-SNAPSHOT"
