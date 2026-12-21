#!/usr/bin/env bash
# Traite les demandes de certificat deposees par l'administration dans le dossier partage.
# Lance par l'unite systemd copro-cert-agent.path (en root).
# Pour chaque <slug>.req : lance add-building-cert.sh <slug>, ecrit <slug>.result (OK ou ERROR: ...).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
QUEUE_DIR="${CERT_QUEUE_DIR:-/home/ubuntu/cert-queue}"
CERT_SCRIPT="${CERT_SCRIPT:-$SCRIPT_DIR/add-building-cert.sh}"

if [[ ! -d "$QUEUE_DIR" ]]; then
  echo "Dossier de file introuvable : $QUEUE_DIR" >&2
  exit 1
fi

while true; do
  shopt -s nullglob
  files=("$QUEUE_DIR"/*.req)
  shopt -u nullglob
  if [[ ${#files[@]} -eq 0 ]]; then
    exit 0
  fi
  for req in "${files[@]}"; do
    name="$(basename "$req" .req)"
    if [[ ! "$name" =~ ^[a-z0-9]([a-z0-9-]*[a-z0-9])?$ ]]; then
      echo "Slug invalide ignore : $name" >&2
      rm -f "$req"
      continue
    fi
    if out="$("$CERT_SCRIPT" "$name" 2>&1)"; then
      printf 'OK\n' > "$QUEUE_DIR/$name.result.tmp"
    else
      summary="$(printf '%s\n' "$out" | tail -n 5 | tr '\n' ' ' | cut -c1-300)"
      printf 'ERROR: %s\n' "$summary" > "$QUEUE_DIR/$name.result.tmp"
    fi
    chmod 644 "$QUEUE_DIR/$name.result.tmp"
    mv -f "$QUEUE_DIR/$name.result.tmp" "$QUEUE_DIR/$name.result"
    rm -f "$req"
  done
done
