# shellcheck shell=bash
# Shared package helpers. Source from scripts/*.sh; keep in sync with the root CLAUDE.md table.

# pkg_dir <service>  ->  prints the service's directory, or returns 1 if unknown.
pkg_dir() {
  case "$1" in
    platform-compose)     echo "deploy" ;;
    smss-chassis)         echo "libs/smss-chassis" ;;
    smss-loan-math)       echo "libs/smss-loan-math" ;;
    cdc-relay|institution-iam|rule-engine|customer-origination|loan-servicing|\
    collections|finance|compliance-reporting|aml|sector-reports|payment-tracker|\
    integration-hub|provider-sim|notifications|documents|audit|exceptions-recon|\
    migration-service)
                          echo "services/$1" ;;
    web-workspace)        echo "apps/web-workspace" ;;
    dfa-mobile)           echo "apps/dfa-android" ;;
    qa-e2e)               echo "tests/e2e" ;;
    *)                    return 1 ;;
  esac
}

ALL_PKGS="platform-compose smss-chassis smss-loan-math cdc-relay institution-iam rule-engine
customer-origination loan-servicing collections finance compliance-reporting aml sector-reports
payment-tracker integration-hub provider-sim notifications documents audit exceptions-recon
web-workspace dfa-mobile migration-service qa-e2e"

# pkg_from_path <repo-relative path>  ->  prints the service that owns the path, or returns 1.
pkg_from_path() {
  local p="$1" pkg dir
  for pkg in $ALL_PKGS; do
    dir="$(pkg_dir "$pkg")"
    case "$p/" in "$dir/"*) echo "$pkg"; return 0 ;; esac
  done
  return 1
}

# pkg_kind <service>  ->  "service" (Testcontainers, cap 2) or "light" (cap 3).
pkg_kind() {
  case "$1" in
    smss-chassis|smss-loan-math|web-workspace|dfa-mobile|platform-compose) echo "light" ;;
    *) echo "service" ;;
  esac
}

# gradle_path <service>  ->  Gradle project path, e.g. :services:finance
gradle_path() {
  local dir
  dir="$(pkg_dir "$1")" || return 1
  echo ":${dir//\//:}"
}
