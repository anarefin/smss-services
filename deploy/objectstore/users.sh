#!/bin/sh
# One-shot: one object-store user per backend service, each with a policy limited to that service's
# buckets (objectstore/service-buckets.list). Runs in the RustFS image, which ships the `rc` admin CLI.
#   user      <service> (access key), secret from the objectstore-creds volume (credentials-init)
#   policy    smss-<service>-s3: read/write objects in its own buckets only; explicit Deny on every
#             delete, on retention / legal-hold changes, governance bypass and bucket configuration;
#             PutObject on smss-audit-roots is allowed for audit alone and denied to every other service.
# vault-bootstrap stores only that scoped key in secret/smss/<service>; the admin key stays here, with the
# object store and with objectstore-bootstrap. Idempotent.
#   users.sh --print-policy <service>   prints the policy JSON and exits (static tests)
set -eu
SERVICES_FILE="${SERVICES_FILE:-/smss/services.list}"
BUCKETS_FILE="${BUCKETS_FILE:-/smss/service-buckets.list}"
S3_CREDS="${S3_CREDS:-/s3creds}"
WORM=smss-audit-roots
[ -r "$BUCKETS_FILE" ] || { echo "bucket map $BUCKETS_FILE not readable" >&2; exit 1; }

buckets_of() { grep -v '^#' "$BUCKETS_FILE" | awk -v s="$1" '$1 == s { print $2 }'; }

policy() {
  svc="$1"; allow=""
  for b in $(buckets_of "$svc"); do
    allow="$allow{\"Effect\":\"Allow\",\"Action\":[\"s3:ListBucket\",\"s3:ListBucketVersions\",\"s3:GetBucketLocation\"],\"Resource\":[\"arn:aws:s3:::$b\"]},"
    allow="$allow{\"Effect\":\"Allow\",\"Action\":[\"s3:GetObject\",\"s3:GetObjectVersion\",\"s3:PutObject\"],\"Resource\":[\"arn:aws:s3:::$b/*\"]},"
  done
  worm=""
  [ "$svc" = audit ] || worm=",{\"Effect\":\"Deny\",\"Action\":[\"s3:PutObject\"],\"Resource\":[\"arn:aws:s3:::$WORM/*\"]}"
  printf '{"Version":"2012-10-17","Statement":[%s{"Effect":"Deny","Action":["s3:DeleteObject","s3:DeleteObjectVersion","s3:DeleteBucket","s3:BypassGovernanceRetention","s3:PutObjectRetention","s3:PutObjectLegalHold","s3:PutBucketObjectLockConfiguration","s3:PutBucketPolicy","s3:DeleteBucketPolicy","s3:PutBucketVersioning","s3:PutBucketLifecycle"],"Resource":["arn:aws:s3:::*","arn:aws:s3:::*/*"]}%s]}\n' \
    "$allow" "$worm"
}

# Backup principal (platform-compose#06): pgBackRest of both PostgreSQL clusters. Only smss-backups; it may
# delete there, because pgBackRest expires backups and WAL past their retention (NFR-AVL-006). No other bucket,
# no retention / lock / bucket-configuration change.
BACKUP_USER=pgbackrest
BACKUP_BUCKET=smss-backups
backup_policy() {
  printf '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":["s3:ListBucket","s3:ListBucketVersions","s3:GetBucketLocation"],"Resource":["arn:aws:s3:::%s"]},{"Effect":"Allow","Action":["s3:GetObject","s3:GetObjectVersion","s3:PutObject","s3:DeleteObject"],"Resource":["arn:aws:s3:::%s/*"]},{"Effect":"Deny","Action":["s3:DeleteObjectVersion","s3:DeleteBucket","s3:BypassGovernanceRetention","s3:PutObjectRetention","s3:PutObjectLegalHold","s3:PutBucketObjectLockConfiguration","s3:PutBucketPolicy","s3:DeleteBucketPolicy","s3:PutBucketVersioning","s3:PutBucketLifecycle"],"Resource":["arn:aws:s3:::*","arn:aws:s3:::*/*"]}]}\n' \
    "$BACKUP_BUCKET" "$BACKUP_BUCKET"
}

if [ "${1:-}" = --print-policy ]; then
  if [ "${2:-}" = "$BACKUP_USER" ]; then backup_policy; else policy "${2:?usage: users.sh --print-policy <service>}"; fi
  exit 0
fi

EP="${S3_ENDPOINT:-http://objectstore:9000}"
export HOME=/tmp
rc alias set smss "$EP" "${S3_ACCESS_KEY:?S3_ACCESS_KEY required}" "${S3_SECRET_KEY:?S3_SECRET_KEY required}" >/dev/null

i=0
until rc admin user ls smss >/dev/null 2>&1; do
  i=$((i+1)); [ "$i" -gt 60 ] && { echo "object store admin API not reachable at $EP"; exit 1; }; sleep 2
done

for svc in $(grep -v '^#' "$SERVICES_FILE"); do
  if rc admin user info smss "$svc" >/dev/null 2>&1; then
    rc admin user passwd smss "$svc" --password-file "$S3_CREDS/$svc" >/dev/null
  else
    rc admin user add smss "$svc" "$(cat "$S3_CREDS/$svc")" >/dev/null
  fi
  f="/tmp/smss-$svc-s3.json"
  policy "$svc" > "$f"
  rc admin policy create smss "smss-$svc-s3" "$f" >/dev/null
  rc admin policy attach smss "smss-$svc-s3" --user "$svc" >/dev/null 2>&1 || true   # already attached on a re-run
  echo "object store: user $svc, policy smss-$svc-s3 ($(buckets_of "$svc" | tr '\n' ' '))"
done
if [ -s "$S3_CREDS/backup/$BACKUP_USER" ]; then
  if rc admin user info smss "$BACKUP_USER" >/dev/null 2>&1; then
    rc admin user passwd smss "$BACKUP_USER" --password-file "$S3_CREDS/backup/$BACKUP_USER" >/dev/null
  else
    rc admin user add smss "$BACKUP_USER" "$(cat "$S3_CREDS/backup/$BACKUP_USER")" >/dev/null
  fi
  backup_policy > /tmp/smss-backup-s3.json
  rc admin policy create smss smss-backup-s3 /tmp/smss-backup-s3.json >/dev/null
  rc admin policy attach smss smss-backup-s3 --user "$BACKUP_USER" >/dev/null 2>&1 || true
  echo "object store: user $BACKUP_USER, policy smss-backup-s3 ($BACKUP_BUCKET)"
fi
rc alias remove smss >/dev/null 2>&1 || true
echo "object store users done"
