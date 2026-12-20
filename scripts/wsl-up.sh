#!/bin/sh
# Podman Machine sur WSL n'execute pas systemd : Podman ne lance donc pas les
# healthchecks tout seul et `podman-compose up` attend indefiniment.
# Ce script lance les healthchecks en boucle pendant le demarrage.
set -eu

cd "$(dirname "$0")/.."

HEALTHCHECK_CONTAINERS="coproprietaires_db_1 coproprietaires_backend_1"

run_healthchecks() {
  for container in $HEALTHCHECK_CONTAINERS; do
    podman healthcheck run "$container" >/dev/null 2>&1 || true
  done
}

run_healthchecks
while :; do
  sleep 2
  run_healthchecks
done &
HC_PID=$!

cleanup() {
  kill "$HC_PID" 2>/dev/null || true
  wait "$HC_PID" 2>/dev/null || true
}
trap cleanup EXIT
trap 'exit 130' INT TERM

podman-compose up -d --build "$@"

cleanup
trap - EXIT INT TERM

podman-compose ps
