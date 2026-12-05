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

# Backup principals (platform-compose#06): pgBackRest of both PostgreSQL clusters, only in smss-backups, one
# key per cluster and role, each limited to its own stanza's prefixes (repositories /daily, /monthly, /yearly):
#   pgbackrest-<stanza>-archive  archive_command inside PostgreSQL: put WAL under <repo>/archive/<stanza>/, read
#                                archive + backups of its stanza (archive-get, a full restore run in the cluster
#                                container); never delete, so a compromised database server cannot erase backups
#   pgbackrest-<stanza>          backup sidecar: backup, expire (delete) and restore of its stanza, its own
#                                restore-test evidence and single-MFI extracts (evidence/restore-test/<stanza>/,
#                                mfi-restore/<stanza>/)
# Listing is bucket-wide (object names only): prefix conditions on s3:ListBucket are not relied on.
# DeleteObjectVersion, retention / lock and bucket-configuration changes are denied to all, so with bucket
# versioning an expire only hides objects until the lifecycle rule (bootstrap.sh) removes them.
BACKUP_BUCKET=smss-backups
BACKUP_REPOS="daily monthly yearly"
BACKUP_PRINCIPALS="pgbackrest-smss:smss:sidecar pgbackrest-smss-archive:smss:archive \
pgbackrest-smss-reporting:smss-reporting:sidecar pgbackrest-smss-reporting-archive:smss-reporting:archive"
LEGACY_BACKUP_USER=pgbackrest      # one key for everything (first #06 cut): removed on the next run

# arns <suffix...>: "arn:aws:s3:::smss-backups/<repo>/<suffix>" for every repository, comma-separated
arns() {
  a=""
  for r in $BACKUP_REPOS; do for x in "$@"; do a="$a${a:+,}\"arn:aws:s3:::$BACKUP_BUCKET/$r/$x\""; done; done
  printf '%s' "$a"
}

backup_policy() {   # backup_policy <stanza> <sidecar|archive>
  st="$1"; role="$2"
  read_res=$(arns "archive/$st/*" "backup/$st/*")
  deny='"s3:DeleteObjectVersion","s3:DeleteBucket","s3:BypassGovernanceRetention","s3:PutObjectRetention","s3:PutObjectLegalHold","s3:PutBucketObjectLockConfiguration","s3:PutBucketPolicy","s3:DeleteBucketPolicy","s3:PutBucketVersioning","s3:PutBucketLifecycle"'
  if [ "$role" = archive ]; then
    write='{"Effect":"Allow","Action":["s3:PutObject"],"Resource":['"$(arns "archive/$st/*")"']}'
    deny='"s3:DeleteObject",'"$deny"
  else
    extra="\"arn:aws:s3:::$BACKUP_BUCKET/evidence/restore-test/$st/*\",\"arn:aws:s3:::$BACKUP_BUCKET/mfi-restore/$st/*\""
    write='{"Effect":"Allow","Action":["s3:PutObject","s3:DeleteObject"],"Resource":['"$read_res"']},{"Effect":"Allow","Action":["s3:PutObject"],"Resource":['"$extra"']}'
  fi
  printf '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":["s3:ListBucket","s3:GetBucketLocation"],"Resource":["arn:aws:s3:::%s"]},{"Effect":"Allow","Action":["s3:GetObject"],"Resource":[%s]},%s,{"Effect":"Deny","Action":[%s],"Resource":["arn:aws:s3:::*","arn:aws:s3:::*/*"]}]}\n' \
    "$BACKUP_BUCKET" "$read_res" "$write" "$deny"
}
backup_principal() {   # backup_principal <user>: prints "<stanza> <role>" or fails
  for p in $BACKUP_PRINCIPALS; do
    [ "${p%%:*}" = "$1" ] || continue
    r="${p#*:}"; echo "${r%%:*} ${r#*:}"; return 0
  done
  return 1
}

# ensure_user <user> <secret file>: the secret never appears on a command line. `rc admin user add` takes the
# secret only as an argument, so a new user is created with a random throwaway secret and at once given the
# real one from the file (passwd --password-file).
ensure_user() {
  if ! rc admin user info smss "$1" >/dev/null 2>&1; then
    rc admin user add smss "$1" "$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')" >/dev/null
  fi
  rc admin user passwd smss "$1" --password-file "$2" >/dev/null
}

if [ "${1:-}" = --print-policy ]; then
  if sr=$(backup_principal "${2:-}"); then
    # shellcheck disable=SC2086
    backup_policy $sr
  else policy "${2:?usage: users.sh --print-policy <service>}"; fi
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
  ensure_user "$svc" "$S3_CREDS/$svc"
  f="/tmp/smss-$svc-s3.json"
  policy "$svc" > "$f"
  rc admin policy create smss "smss-$svc-s3" "$f" >/dev/null
  rc admin policy attach smss "smss-$svc-s3" --user "$svc" >/dev/null 2>&1 || true   # already attached on a re-run
  echo "object store: user $svc, policy smss-$svc-s3 ($(buckets_of "$svc" | tr '\n' ' '))"
done
for p in $BACKUP_PRINCIPALS; do
  u="${p%%:*}"; f="$S3_CREDS/backup/$u/secret"
  [ -s "$f" ] || { echo "object store: no credential for backup principal $u ($f)" >&2; exit 1; }
  ensure_user "$u" "$f"
  # shellcheck disable=SC2046
  backup_policy $(backup_principal "$u") > "/tmp/smss-$u-s3.json"
  rc admin policy create smss "smss-$u-s3" "/tmp/smss-$u-s3.json" >/dev/null
  rc admin policy attach smss "smss-$u-s3" --user "$u" >/dev/null 2>&1 || true
  echo "object store: user $u, policy smss-$u-s3 ($BACKUP_BUCKET, $(backup_principal "$u"))"
done
if rc admin user info smss "$LEGACY_BACKUP_USER" >/dev/null 2>&1; then
  rc admin user rm smss "$LEGACY_BACKUP_USER" >/dev/null && echo "object store: removed legacy backup user $LEGACY_BACKUP_USER"
fi
rc alias remove smss >/dev/null 2>&1 || true
echo "object store users done"
