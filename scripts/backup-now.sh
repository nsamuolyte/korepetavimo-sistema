#!/usr/bin/env bash
# Sukuria atsarginę DB kopiją dabar. Naudojimas: ./scripts/backup-now.sh
set -euo pipefail

cd "$(dirname "$0")/.."
stack=$(sed -n 's/^DB_STACK_NAME=//p' .env | tr -d '\r' | tail -n 1)
[[ "$stack" =~ ^korepetavimo-v9-[a-f0-9]{24}$ ]] || { echo "Pirma paleiskite setup.cmd" >&2; exit 1; }
mkdir -p backups
docker compose --project-name "$stack" --env-file .env -f compose.yaml exec -T db-backup sh -c \
  'f="/backups/${PGDATABASE}_$(date +%Y%m%d_%H%M%S).dump"; pg_dump -Fc -f "$f" && echo "Sukurta: $f"'
