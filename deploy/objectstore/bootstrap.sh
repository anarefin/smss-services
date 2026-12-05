#!/bin/sh
# One-shot (platform-compose#02): creates the S3 buckets services need on the object store
# (§21.2: S3-compatible, versioned, WORM bucket for audit roots). Idempotent.
#   smss-audit-roots   object lock (WORM) + default retention: audit daily root hashes
#   smss-cdc-archive   cdc-relay event archive
#   smss-documents     documents service objects
#   smss-reports       generated regulatory / sector report files
#   smss-backups       PostgreSQL backups (platform-compose#06)
# Retention mode/period are [Default] values, configurable per environment: AUDIT_ROOTS_LOCK_MODE
# (GOVERNANCE | COMPLIANCE) defaults to COMPLIANCE everywhere except SMSS_ENVIRONMENT=dev, where
# GOVERNANCE lets a developer reset a local volume. Service access is per-service users (users.sh).
#   bootstrap.sh --print-lock-mode   prints the resolved mode and exits (static tests)
set -eu
ENVIRONMENT="${SMSS_ENVIRONMENT:-dev}"
if [ -n "${AUDIT_ROOTS_LOCK_MODE:-}" ]; then LOCK_MODE="$AUDIT_ROOTS_LOCK_MODE"
elif [ "$ENVIRONMENT" = dev ]; then LOCK_MODE=GOVERNANCE
else LOCK_MODE=COMPLIANCE
fi
case "$LOCK_MODE" in
  GOVERNANCE|COMPLIANCE) ;;
  *) echo "AUDIT_ROOTS_LOCK_MODE must be GOVERNANCE or COMPLIANCE, got '$LOCK_MODE'" >&2; exit 2 ;;
esac
if [ "${1:-}" = --print-lock-mode ]; then echo "$LOCK_MODE"; exit 0; fi
EP="${S3_ENDPOINT:-http://objectstore:9000}"
export AWS_ACCESS_KEY_ID="$S3_ACCESS_KEY" AWS_SECRET_ACCESS_KEY="$S3_SECRET_KEY"
export AWS_DEFAULT_REGION="${S3_REGION:-us-east-1}" AWS_EC2_METADATA_DISABLED=true AWS_PAGER=""
s3() { aws --endpoint-url "$EP" s3api "$@"; }

i=0
until s3 list-buckets >/dev/null 2>&1; do
  i=$((i+1)); [ "$i" -gt 60 ] && { echo "object store not reachable at $EP"; exit 1; }; sleep 2
done

exists() { s3 head-bucket --bucket "$1" >/dev/null 2>&1; }

WORM=smss-audit-roots
if ! exists "$WORM"; then
  s3 create-bucket --bucket "$WORM" --object-lock-enabled-for-bucket >/dev/null
  echo "created $WORM (object lock)"
fi
s3 put-object-lock-configuration --bucket "$WORM" --object-lock-configuration \
  "{\"ObjectLockEnabled\":\"Enabled\",\"Rule\":{\"DefaultRetention\":{\"Mode\":\"$LOCK_MODE\",\"Days\":${AUDIT_ROOTS_RETENTION_DAYS:-3650}}}}"

for b in smss-cdc-archive smss-documents smss-reports smss-backups; do
  if ! exists "$b"; then s3 create-bucket --bucket "$b" >/dev/null; echo "created $b"; fi
  s3 put-bucket-versioning --bucket "$b" --versioning-configuration Status=Enabled
done
# smss-backups (platform-compose#06): pgBackRest enforces retention itself (expire). Versioning keeps an
# expired or deleted object as a noncurrent version, so an accidental or malicious expire (the sidecar keys
# may delete; no key may delete a version) can be undone for SMSS_BACKUP_NONCURRENT_DAYS. [Default] 35 days =
# the PITR window, so a bad expire is always noticed by a monthly restore test before its data is gone; the
# lifecycle rule then removes noncurrent versions so retention still bounds storage. 0 = no rule: every
# version is kept for ever (storage grows without bound).
NONCURRENT_DAYS="${SMSS_BACKUP_NONCURRENT_DAYS:-35}"
case "$NONCURRENT_DAYS" in ''|*[!0-9]*) echo "SMSS_BACKUP_NONCURRENT_DAYS must be a whole number of days" >&2; exit 2 ;; esac
if [ "$NONCURRENT_DAYS" -gt 0 ]; then
  s3 put-bucket-lifecycle-configuration --bucket smss-backups --lifecycle-configuration \
    "{\"Rules\":[{\"ID\":\"expire-noncurrent\",\"Status\":\"Enabled\",\"Filter\":{\"Prefix\":\"\"},\"NoncurrentVersionExpiration\":{\"NoncurrentDays\":$NONCURRENT_DAYS},\"Expiration\":{\"ExpiredObjectDeleteMarker\":true}}]}" \
    || echo "WARNING: lifecycle rule on smss-backups not accepted by the object store; noncurrent versions are kept"
else
  s3 delete-bucket-lifecycle --bucket smss-backups 2>/dev/null || true
  echo "smss-backups: no lifecycle rule (SMSS_BACKUP_NONCURRENT_DAYS=0): noncurrent versions are kept"
fi
echo "object store bootstrap done (audit roots lock mode $LOCK_MODE)"
