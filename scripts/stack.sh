#!/usr/bin/env bash
# Local infrastructure through Docker Compose (PT-E01-S03). Usage:
#   scripts/stack.sh dev|stable up        start Postgres, S3, mail catcher for that tier
#   scripts/stack.sh dev|stable down      stop it (data kept)
#   scripts/stack.sh dev reset            wipe dev volumes and databases, migrate, seed
#   scripts/stack.sh dev|stable logs
#   scripts/stack.sh couchbase up|down    the shared Couchbase (both tiers), plus first-run setup
# Passwords come from config/<tier>.env (git-ignored). Dev and stable have separate project
# names, ports and volumes, so they run side by side.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
tier="${1:-}"; action="${2:-}"

usage() { sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'; exit 1; }
[[ -n "$tier" && -n "$action" ]] || usage

load_env() {
  local file="config/$1.env" line key
  [[ -f "$file" ]] || { echo "Missing $file. Copy config/$1.env.example first." >&2; exit 1; }
  # Read KEY=value lines literally (no shell interpretation), like the Gradle run task does.
  while IFS= read -r line || [[ -n "$line" ]]; do
    line="${line#"${line%%[![:space:]]*}"}"
    [[ -z "$line" || "$line" == \#* || "$line" != *=* ]] && continue
    key="${line%%=*}"
    export "$key=${line#*=}"
  done < "$file"
}

case "$tier" in
  dev)    export TIER=dev    POSTGRES_HOST_PORT=5433 S3_HOST_PORT=9000 MAIL_SMTP_HOST_PORT=1025 MAIL_UI_HOST_PORT=8025 ;;
  stable) export TIER=stable POSTGRES_HOST_PORT=5434 S3_HOST_PORT=9100 MAIL_SMTP_HOST_PORT=1125 MAIL_UI_HOST_PORT=8125 ;;
  couchbase) ;;
  *) usage ;;
esac

if [[ "$tier" == "couchbase" ]]; then
  export TIER=shared
  : "${COUCHBASE_ADMIN_PASSWORD:?export COUCHBASE_ADMIN_PASSWORD (chosen locally, for the console)}"
  dev_pw="$(grep -E '^COUCHBASE_PASSWORD=' config/dev.env | cut -d= -f2-)"
  stable_pw="$(grep -E '^COUCHBASE_PASSWORD=' config/stable.env | cut -d= -f2-)"
  export COUCHBASE_DEV_PASSWORD="$dev_pw" COUCHBASE_STABLE_PASSWORD="$stable_pw"
  # postgres and friends are not part of this stack; only the couchbase profile services run.
  export POSTGRES_PASSWORD=unused POSTGRES_HOST_PORT=0 S3_HOST_PORT=0 MAIL_SMTP_HOST_PORT=0 MAIL_UI_HOST_PORT=0
  case "$action" in
    up)   docker compose -p pt-couchbase --profile couchbase up -d couchbase couchbase-init
          echo "Console: http://localhost:8091  (Administrator / the COUCHBASE_ADMIN_PASSWORD value)" ;;
    down) docker compose -p pt-couchbase --profile couchbase down ;;
    *) usage ;;
  esac
  exit 0
fi

load_env "$tier"
compose=(docker compose -p "pt-$tier")
case "$action" in
  up)   "${compose[@]}" up -d postgres s3 mail
        echo "Postgres localhost:$POSTGRES_HOST_PORT (set POSTGRES_PORT=$POSTGRES_HOST_PORT in config/$tier.env)"
        echo "S3 http://localhost:$S3_HOST_PORT   Mail UI http://localhost:$MAIL_UI_HOST_PORT (SMTP $MAIL_SMTP_HOST_PORT)" ;;
  down) "${compose[@]}" down ;;
  logs) "${compose[@]}" logs -f ;;
  reset)
    [[ "$tier" == "dev" ]] || { echo "Only the dev tier can be reset. Stable data is never wiped by a script." >&2; exit 1; }
    "${compose[@]}" down -v          # disposable volumes: Postgres and S3 start empty
    "${compose[@]}" up -d --wait postgres s3 mail
    ./gradlew --console=plain :api:seed -PseedReset=true ;;
  *) usage ;;
esac
