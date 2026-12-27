#!/usr/bin/env bash
# Points git at the versioned hooks in .githooks (run once after cloning).
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
git config core.hooksPath .githooks
chmod +x .githooks/*
echo "Git hooks installed from .githooks (commit-msg, pre-commit)."
