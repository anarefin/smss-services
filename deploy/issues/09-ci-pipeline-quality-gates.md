# 09: CI pipeline with build, security scans, SBOM, scope check and isolation-suite gate

**Requirements:** FR-PLT-015 (CI gate part; suite owned by qa-e2e)

**What to build:** A GitLab CI pipeline that builds and tests every changed package, runs SAST, dependency and container scans, produces an SBOM per image, lints contracts, runs the scope check and the no-egress test, and on release candidates runs the qa-e2e cross-MFI isolation suite as a blocking gate.

**Blocked by:** #01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository; #03 No-egress internal networks and automated egress-refused test; qa-e2e#02 Cross-MFI isolation suite (§24.3) as a blocking release gate; #12 Layering and code-style check for D-27 to D-31 (no ArchUnit)

**Status:** ready-for-agent

- [ ] Merge-request pipeline builds and tests only changed modules and runs the repository scope check.
- [ ] SAST and dependency scan run on every build; container scan and SBOM run for every service image.
- [ ] OpenAPI and JSON Schema lint run on every change under contracts.
- [ ] The layering check (#12) runs on every changed service and `-PskipLayering=true` is refused in the pipeline.
- [ ] Coverage gate from the service convention fails the pipeline below 90 % lines on the `service` package.
- [ ] The no-egress test (INT-005) runs in the pipeline environment.
- [ ] Release pipeline runs the cross-MFI isolation suite; a single failure blocks the release (FR-PLT-015).
