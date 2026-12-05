#!/bin/sh
# One-shot (platform-compose#02): creates the S3 buckets services need on the object store
# (§21.2: S3-compatible, versioned, WORM bucket for audit roots). Idempotent.
#   smss-audit-roots   object lock (WORM) + default retention: audit daily root hashes
#   smss-cdc-archive   cdc-relay event archive
#   smss-documents     documents service objects
#   smss-reports       generated regulatory / sector report files
#   smss-backups       PostgreSQL backups (platform-compose#06)
# Retention mode/period are [Default] values, configurable per environment.
set -eu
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
  "{\"ObjectLockEnabled\":\"Enabled\",\"Rule\":{\"DefaultRetention\":{\"Mode\":\"${AUDIT_ROOTS_LOCK_MODE:-GOVERNANCE}\",\"Days\":${AUDIT_ROOTS_RETENTION_DAYS:-3650}}}}"

for b in smss-cdc-archive smss-documents smss-reports smss-backups; do
  if ! exists "$b"; then s3 create-bucket --bucket "$b" >/dev/null; echo "created $b"; fi
  s3 put-bucket-versioning --bucket "$b" --versioning-configuration Status=Enabled
done
echo "object store bootstrap done"
