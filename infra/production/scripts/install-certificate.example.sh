#!/usr/bin/env bash
# Certbot deploy hook template: validate then install file secrets and recreate proxy only.
set -euo pipefail
umask 077
[[ $(id -u) == 0 ]] || exit 1
source /etc/vetmanager/site.conf
[[ "$VET_SECRETS_DIR" == /etc/vetmanager/secrets ]] || exit 64
case "$VET_DOMAIN" in example.com|*.example.com|invalid|*.invalid) exit 64;; esac
[[ "$VET_DOMAIN" =~ ^[a-zA-Z0-9][a-zA-Z0-9.-]+[a-zA-Z0-9]$ ]] || exit 64
case " ${RENEWED_DOMAINS:-} " in *" $VET_DOMAIN "*) ;; *) exit 0;; esac
: "${RENEWED_LINEAGE:?}"
RENEWED_LINEAGE=$(readlink -f "$RENEWED_LINEAGE")
[[ "$RENEWED_LINEAGE" == /etc/letsencrypt/live/* ]] || exit 64
release=$(readlink -f "$VET_RELEASE_LINK")
[[ "$release" == /srv/vetmanager/releases/* ]] || exit 64
exec 9>/run/lock/vetmanager-certificate.lock
flock -n 9 || exit 75
openssl x509 -in "$RENEWED_LINEAGE/cert.pem" -noout -checkhost "$VET_DOMAIN" >/dev/null
openssl x509 -in "$RENEWED_LINEAGE/cert.pem" -noout -checkend 604800 >/dev/null
openssl verify -CApath /etc/ssl/certs -untrusted "$RENEWED_LINEAGE/chain.pem" "$RENEWED_LINEAGE/cert.pem" >/dev/null
certificate_key=$(openssl x509 -in "$RENEWED_LINEAGE/cert.pem" -pubkey -noout | openssl pkey -pubin -outform DER | sha256sum)
private_key=$(openssl pkey -in "$RENEWED_LINEAGE/privkey.pem" -pubout -outform DER | sha256sum)
[[ "$certificate_key" == "$private_key" ]] || exit 1
stage=$(mktemp -d /etc/vetmanager/certificate.XXXXXXXX)
cleanup(){ rm -f -- "$stage/new.crt" "$stage/new.key" "$stage/old.crt" "$stage/old.key"; rmdir -- "$stage"; }
trap cleanup EXIT
previous=false
if [[ -f "$VET_SECRETS_DIR/tls.crt" && -f "$VET_SECRETS_DIR/tls.key" ]]; then
 cp -- "$VET_SECRETS_DIR/tls.crt" "$stage/old.crt"; cp -- "$VET_SECRETS_DIR/tls.key" "$stage/old.key"; previous=true
fi
install -m 0600 "$RENEWED_LINEAGE/fullchain.pem" "$stage/new.crt"
install -m 0600 "$RENEWED_LINEAGE/privkey.pem" "$stage/new.key"
setfacl -m u:101:r "$stage/new.crt" "$stage/new.key"
compose=(docker compose --project-directory "$release" --env-file "$VET_PRODUCTION_ENV" -f "$release/docker-compose.yml" -f "$release/infra/production/compose.production.yml")
# Both files are prepared before consumer recreation; existing proxy holds its old mounts/certificate.
if mv -- "$stage/new.crt" "$VET_SECRETS_DIR/tls.crt" && mv -- "$stage/new.key" "$VET_SECRETS_DIR/tls.key"; then
 if [[ "${VET_CERT_INSTALL_ONLY:-0}" == 1 ]]; then exit 0; fi
 if "${compose[@]}" up -d --no-build --pull never --no-deps --force-recreate --wait --wait-timeout 90 proxy; then exit 0; fi
fi
# Restore old pair on failure, retaining a failed exit status for monitoring.
if "$previous"; then
 install -m 0600 "$stage/old.crt" "$VET_SECRETS_DIR/tls.crt"; install -m 0600 "$stage/old.key" "$VET_SECRETS_DIR/tls.key"
 setfacl -m u:101:r "$VET_SECRETS_DIR/tls.crt" "$VET_SECRETS_DIR/tls.key"
 "${compose[@]}" up -d --no-build --pull never --no-deps --force-recreate --wait --wait-timeout 90 proxy || true
fi
exit 1
