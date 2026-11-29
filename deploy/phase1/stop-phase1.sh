#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_FILE="${SCRIPT_DIR}/docker-compose.phase1.yml"

if [ "${1:-}" = "--volumes" ]; then
  docker compose -f "${COMPOSE_FILE}" --profile rmi --profile neo4j down -v
else
  docker compose -f "${COMPOSE_FILE}" --profile rmi --profile neo4j down
fi
