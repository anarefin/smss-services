# 13: Layered-jar service images and out-of-memory exit

**Requirements:** D-15 (Dockerfile build in build-logic)

**What to build:** Service images split the Spring Boot jar into layers so a rebuild after a code change ships only the application layer. Every service Dockerfile (and the template that generates it) becomes two stages: the first runs `java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted`; the second copies `dependencies/`, `spring-boot-loader/`, `snapshot-dependencies/` and `application/` in that order, runs as the existing non-root `smss` user, and starts `org.springframework.boot.loader.launch.JarLauncher`. Compose's shared `JAVA_TOOL_OPTIONS` gains `-XX:+ExitOnOutOfMemoryError` so a JVM out of memory restarts rather than limping. Pattern taken from BitsPay `services/*/Dockerfile`.

**Blocked by:** #01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; #02 Compose infrastructure stack with health checks and per-service entry template

**Status:** needs-triage

- [ ] All 18 service Dockerfiles and the build-logic `dockerImage` task produce layered images from the existing `build/libs/app.jar`; the base image stays `eclipse-temurin:25-jre-alpine`.
- [ ] A test changes one class in one service, rebuilds, and shows that only the `application` layer changed (`docker history` or digest comparison).
- [ ] Containers still run as the non-root `smss` user and pass their current healthchecks unchanged (alpine has no bash, so BitsPay's `/dev/tcp` healthcheck is not copied).
- [ ] `JAVA_TOOL_OPTIONS` in the Compose `x-service` anchor includes `-XX:+ExitOnOutOfMemoryError`; a note in `deploy/README.md` says why.
- [ ] `deploy/scripts/clean-build-check` passes.

## Comments

- Source: BitsPay comparison, 2026-12-06.
