#!/usr/bin/env bash
# Ajoute le certificat Let's Encrypt d'un sous-domaine d'immeuble et recharge Nginx.
# Usage : sudo scripts/add-building-cert.sh <slug>
set -euo pipefail

BASE_DOMAIN="${TENANT_BASE_DOMAIN:-coproprietaires.ma}"
WEBROOT="${CERTBOT_WEBROOT:-/var/www/certbot}"
CERT_NAME="${CERT_NAME:-$BASE_DOMAIN}"

if [[ $# -ne 1 ]]; then
  echo "Usage : sudo $0 <slug>" >&2
  exit 2
fi

SLUG="$1"
if [[ ! "$SLUG" =~ ^[a-z0-9]([a-z0-9-]*[a-z0-9])?$ ]]; then
  echo "Slug invalide : $SLUG (minuscules, chiffres et tirets seulement)" >&2
  exit 2
fi

if [[ ${EUID:-$(id -u)} -ne 0 ]]; then
  echo "Lancer avec sudo : sudo $0 $SLUG" >&2
  exit 1
fi

DOMAIN="$SLUG.$BASE_DOMAIN"
CERT_FILE="/etc/letsencrypt/live/$CERT_NAME/fullchain.pem"

if [[ ! -f "$CERT_FILE" ]]; then
  echo "Certificat introuvable : $CERT_FILE" >&2
  exit 1
fi

# Domaines deja couverts par le certificat (domaine principal et sous-domaines).
mapfile -t DOMAINS < <(openssl x509 -in "$CERT_FILE" -noout -ext subjectAltName \
  | grep -oE 'DNS:[^, ]+' | sed 's/^DNS://' | sort -u)

if printf '%s\n' "${DOMAINS[@]}" | grep -qx "$DOMAIN"; then
  echo "Le certificat couvre deja $DOMAIN."
else
  if ! command -v certbot >/dev/null; then
    echo "certbot n'est pas installe" >&2
    exit 1
  fi
  ARGS=()
  for d in "${DOMAINS[@]}" "$DOMAIN"; do
    ARGS+=(-d "$d")
  done
  certbot certonly --webroot -w "$WEBROOT" --cert-name "$CERT_NAME" \
    --expand --non-interactive --agree-tos "${ARGS[@]}"
  echo "Certificat etendu a $DOMAIN."
fi

nginx -t
systemctl reload nginx
echo "Nginx recharge. $DOMAIN est pret (le DNS *.${BASE_DOMAIN} doit pointer vers ce serveur)."
