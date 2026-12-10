#!/usr/bin/env bash
# REVIEW/INSTALL ONLY AFTER AUTHORIZATION. No remote repository is configured by this template.
set -euo pipefail
umask 077
[[ $(id -u) == 0 ]] || { echo 'Root service required' >&2; exit 1; }
source /etc/vetmanager/site.conf
: "${RESTIC_REPOSITORY:?}" "${RESTIC_PASSWORD_FILE:?}"
[[ "$RESTIC_REPOSITORY" != REEMPLAZAR* ]] || exit 64
release=$(readlink -f "$VET_RELEASE_LINK")
[[ "$release" == /srv/vetmanager/releases/* ]] || exit 64
exec 9>/run/lock/vetmanager-backup.lock
flock -n 9 || exit 75
# This directory MUST be a previously approved encrypted staging filesystem, not the MySQL disk.
stage_root=/var/lib/vetmanager-backup
[[ -d "$stage_root" ]] || exit 1
free_mib=$(df -Pm "$stage_root" | awk 'NR==2 {print $4}')
[[ "$free_mib" -ge "${VET_BACKUP_MIN_FREE_MIB:-2048}" ]] || { echo 'Insufficient backup staging space' >&2; exit 1; }
stage=$(mktemp -d "$stage_root/run.XXXXXXXX")
cleanup(){ rm -f -- "$stage/database.sql" "$stage/manifest.json"; rmdir -- "$stage"; }
trap cleanup EXIT
compose=(docker compose --project-directory "$release" --env-file "$VET_PRODUCTION_ENV" -f "$release/docker-compose.yml" -f "$release/infra/production/compose.production.yml")
# File is consumed by restic only after mysqldump succeeds: a broken pipe cannot be mistaken for a full dump.
"${compose[@]}" exec -T mysql sh -c 'export MYSQL_PWD="$(cat /run/secrets/mysql_backup_password)"; exec mysqldump --user=vet_backup --single-transaction --no-tablespaces --hex-blob --set-gtid-purged=OFF --skip-add-drop-table --default-character-set=utf8mb4 "$MYSQL_DATABASE"' > "$stage/database.sql"
[[ -s "$stage/database.sql" ]] || exit 1
python3 - "$stage" "$release" <<'PY'
import datetime,hashlib,json,sys
from pathlib import Path
stage=Path(sys.argv[1]);source=stage/'database.sql';digest=hashlib.sha256()
with source.open('rb') as stream:
 for block in iter(lambda:stream.read(1024*1024),b''):digest.update(block)
(stage/'manifest.json').write_text(json.dumps({'createdAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'release':Path(sys.argv[2]).name,'sha256':digest.hexdigest(),'bytes':source.stat().st_size,'format':'single-schema-mysqldump-no-drop'}),encoding='utf-8')
PY
restic backup "$stage" --tag vetmanager-business --quiet
# Only exit 0 advances freshness; monitoring must alert on failed units AND stale last success.
install -d -m 0700 /var/lib/vetmanager
cp -- "$stage/manifest.json" /var/lib/vetmanager/.backup-last-success.tmp
mv -- /var/lib/vetmanager/.backup-last-success.tmp /var/lib/vetmanager/backup-last-success.json
printf '%s\n' 'BACKUP_COMPLETE'
