#!/usr/bin/env bash
# platform-compose#01: "a clean checkout builds every existing module with one command".
# Exports the committed tree (HEAD; no local build output, caches or untracked files) to a temp dir
# and runs one `./gradlew build` there. Extra arguments go to Gradle, e.g. `-x test` for a quick check.
# Services resolve smss-chassis / smss-loan-math from Reposilite (D-16): start it first, or publish the
# libraries to mavenLocal. apps/dfa-android is a separate Android build (D-15) and is not included.
set -euo pipefail

repo="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
work="$(mktemp -d "${TMPDIR:-/tmp}/smss-clean-build.XXXXXX")"
trap 'rm -rf "$work"' EXIT

(cd "$repo" && git archive --format=tar HEAD) | tar -x -C "$work"
cd "$work"
./gradlew --no-build-cache build "$@"
echo "clean-build-check: OK (HEAD $(git -C "$repo" rev-parse --short HEAD))"
