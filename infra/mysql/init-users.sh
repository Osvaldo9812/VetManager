#!/bin/bash
# Executed/sourced by the official entrypoint only when /var/lib/mysql is empty.
set -eu
case "$MYSQL_DATABASE" in ''|*[!a-zA-Z0-9_]*) echo 'Invalid database identifier' >&2; exit 1;; esac
app_password="$(cat /run/secrets/mysql_app_password)"
migrator_password="$(cat /run/secrets/mysql_migrator_password)"
backup_password="$(cat /run/secrets/mysql_backup_password)"
for secret in "$app_password" "$migrator_password" "$backup_password"; do
 case "$secret" in ''|*[!a-zA-Z0-9_-]*) echo 'Use generated URL-safe database secrets' >&2; exit 1;; esac
 if [ "${#secret}" -lt 32 ]; then echo 'Database secret too short' >&2; exit 1; fi
done
export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"
mysql --protocol=socket -uroot <<SQL
CREATE USER 'vet_app'@'%' IDENTIFIED BY '${app_password}';
CREATE USER 'vet_migrator'@'%' IDENTIFIED BY '${migrator_password}';
CREATE USER 'vet_backup'@'%' IDENTIFIED BY '${backup_password}';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`${MYSQL_DATABASE}\`.* TO 'vet_app'@'%';
GRANT ALL PRIVILEGES ON \`${MYSQL_DATABASE}\`.* TO 'vet_migrator'@'%';
GRANT SELECT, SHOW VIEW, TRIGGER, EVENT ON \`${MYSQL_DATABASE}\`.* TO 'vet_backup'@'%';
SQL
unset app_password migrator_password backup_password secret MYSQL_PWD
