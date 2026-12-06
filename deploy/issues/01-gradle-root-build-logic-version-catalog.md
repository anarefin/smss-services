# 01: Gradle root, build-logic convention plugins, version catalog template and local Maven repository

**Requirements:** None in SPEC.md (D-15, D-16 foundation)

**What to build:** A Gradle Kotlin-DSL multi-project root that every package can join as its own module, with convention plugins for libraries and for Spring Boot services, a version-catalog template each service copies and pins on its own, and a local Maven repository (Reposilite) that libraries publish to and services resolve from. A library author applies the library convention and publishes a versioned artifact; a service author applies the service convention and gets Java 25, Spring Boot 4, Spring Data JPA, Flyway, MapStruct, a container image build, OpenAPI lint and the coverage gate without further setup.

**Blocked by:** None (can start immediately)

**Status:** done

- [x] The root build lists every package from the root package table as its own module; no module depends on another through a project dependency (D-16).
- [x] Service convention applies Java 25, Spring Boot 4, Spring Data JPA, Flyway, MapStruct annotation processing and a container image build; it does not add Spring Modulith, jOOQ, Lombok or ArchUnit (D-15, D-27–D-32).
- [x] Service convention fails the build when line coverage of the `service` package is below 90 %; library convention supports a 100 % branch gate that smss-loan-math switches on (D-32).
- [x] Library convention publishes semantic-versioned artifacts to the local Maven repository; a sample consumer resolves a published version by coordinates only (D-16).
- [x] The local Maven repository runs as its own container, starts alone, and persists artifacts across restarts.
  Automated: `ReposiliteComposeTest` (compose model). Manual 2026-12-05: `up -d reposilite` alone, published smss-chassis 0.1.0-SNAPSHOT, `down` + `up -d reposilite`, metadata still served.
- [x] OpenAPI 3.1 and JSON Schema lint run as part of the build for any package that has a contracts folder.
- [x] Version-catalog template documents how a service pins its own smss-chassis and smss-loan-math versions.
- [x] A clean checkout builds every existing module with one command.

## Implementation notes (platform-compose#01)
- Tests: `./gradlew -p build-logic test` (TestKit, names `PC01_*`); root `./gradlew build` also runs them.
- Service catalog: copy `gradle/templates/service.versions.toml` to `services/<name>/gradle/smss.versions.toml`; accessor `smss<Name>` (e.g. `smssAml.smss.chassis`).
- Library branch gate: `smssLibrary { requireFullBranchCoverage.set(true) }`. Service line gate is on by default (`-PenforceCoverage=false` local escape only).
- Contract lint: `lintContracts` on every JVM module over its own `<pkg-dir>/contracts/`, and at the root over the `contracts/` folders of the non-JVM packages (`deploy/`, `apps/web-workspace/`, `apps/dfa-android/`).
- Image: `./gradlew :services:<name>:dockerImage` -> `smss/<name>:dev`.
- Publish: `./gradlew :libs:<lib>:publish -PsmssRepoUser=... -PsmssRepoPassword=...`; version must be semver; `-SNAPSHOT` goes to `snapshots`, others to `releases`.
