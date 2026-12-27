#!/usr/bin/env bash
# One-command dev reset (PT-E01-S03, S41): wipe the dev databases and rebuild them from the
# migrations plus seed data. Works for both Docker and natively installed databases. Refuses to
# run unless SEED_ALLOWED=true, the hosts are local and the Stripe key is not live (SeedGuard).
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
./gradlew --console=plain :api:seed -PseedReset=true
