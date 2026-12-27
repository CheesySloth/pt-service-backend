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
# The Gradle run task reads the file itself (literally, so special characters in passwords are safe).
cd "$root" && ./gradlew :api:run -PappEnv="$env_name"
