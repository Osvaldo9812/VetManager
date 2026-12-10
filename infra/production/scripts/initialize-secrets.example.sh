#!/usr/bin/env bash
# Future Ubuntu host only, after authorization. Never rotates existing credentials.
set -euo pipefail
umask 077
[[ $(uname -s) == Linux && $(id -u) == 0 ]] || exit 64
options=$(docker info --format '{{json .SecurityOptions}}')
if grep -Eq 'rootless|userns' <<< "$options"; then echo 'Review mapped UID/secret provider first' >&2; exit 64; fi
target=/etc/vetmanager/secrets
[[ -d "$target" ]] || exit 1
[[ -z $(find "$target" -mindepth 1 -maxdepth 1 -print -quit) ]] || { echo 'Existing secret directory; no overwrite allowed' >&2; exit 1; }
chmod 0700 "$target"
set -C
for name in db_root_password db_app_password db_migrator_password db_backup_password bootstrap_password; do
 openssl rand -base64 32 | tr -- '+/' '-_' | tr -d '=\n' > "$target/$name"
done
openssl rand -base64 32 | tr -d '\n' > "$target/jwt_key"
chmod 0600 "$target"/*
setfacl -m u:999:r "$target/db_root_password" "$target/db_backup_password"
setfacl -m u:999:r,u:10001:r "$target/db_app_password" "$target/db_migrator_password"
setfacl -m u:10001:r "$target/jwt_key" "$target/bootstrap_password"
printf '%s\n' 'Private files created with named consumer ACLs; no values displayed.'
