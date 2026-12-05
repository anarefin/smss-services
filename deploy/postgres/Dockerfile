# PostgreSQL with pgBackRest (platform-compose#06, NFR-AVL-003 / NFR-AVL-006). One image for the operational
# and reporting clusters (archive-push runs inside PostgreSQL) and for their backup sidecars (backup, expire,
# restore test, single-MFI restore), so the pgBackRest and PostgreSQL versions always match.
# Packages come from the Alpine repository at image build time on the host; no container fetches anything
# at runtime (INT-005).
FROM postgres:18-alpine
RUN apk add --no-cache 'pgbackrest>=2.58' curl tzdata \
 && install -d -o postgres -g postgres -m 0750 /var/log/pgbackrest /var/spool/pgbackrest /var/lib/pgbackrest \
 && install -d -o postgres -g postgres -m 0750 /var/lib/smss-backup
