# 12: Layering and code-style check for D-27 to D-31 (no ArchUnit)

**Requirements:** D-15, D-27, D-28, D-29, D-31

**What to build:** A build-time check that every service follows the layered structure, since D-15 rules out ArchUnit and nothing enforces D-27 today. It is a Gradle task registered by `smss.java-conventions` and wired into `check` (preferred), or `scripts/check-layering.sh` called from `scripts/finish-service.sh`. It scans `src/main/java` and fails with a file-and-rule message. Pattern taken from BitsPay `tools/check_layering.sh` (grep rules), with smss's rules in place of BitsPay's.

**Blocked by:** #01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository

**Status:** needs-triage

- [ ] Fails on package folders outside the D-27 set that signal another style: `domain`, `adapter(s)`, `port(s)`, `usecase(s)`, `application`, `infrastructure`, `hexagonal`.
- [ ] Fails when a class under `controller/` or `scheduler/` imports from `repository/` (business logic lives only in `@Service`, D-31).
- [ ] Fails when `@Transactional` appears outside `service/` (D-30: entity plus outbox row saved in one service method).
- [ ] Fails when a class under `entity/` appears in a `controller/` method signature (D-31).
- [ ] Fails on `double`, `float`, `Double` or `Float` in `entity/`, `dto/` and `service/` (money is BigDecimal or chassis Money); comment lines are ignored.
- [ ] Fails on imports of Lombok, Spring Modulith or jOOQ (D-15, D-28).
- [ ] Each rule has a test with a passing and a failing fixture in `build-logic/src/test`.
- [ ] Runs on every service in `./gradlew build`; `-PskipLayering=true` exists only for local spikes and is refused in CI (#09).

## Comments

- Source: BitsPay comparison, 2026-12-06. BitsPay's grep checks: forbidden hexagonal folders, repository imports outside the service layer, `@Transactional` only in `service/impl`, no `KafkaTemplate`, no floating point, no `project(":` dependency. The Kafka and integer-money rules do not apply to smss (D-30, D-31).
