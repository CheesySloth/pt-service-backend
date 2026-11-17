#!/usr/bin/env bash
# Run the API with the variables for one environment: scripts/run.sh dev|stable
set -euo pipefail
env_name="${1:-dev}"
root="$(cd "$(dirname "$0")/.." && pwd)"
file="$root/config/$env_name.env"
if [[ ! -f "$file" ]]; then
  echo "Missing $file. Copy config/$env_name.env.example to config/$env_name.env first." >&2
  exit 1
fi
set -a; source "$file"; set +a
cd "$root" && ./gradlew :api:run
