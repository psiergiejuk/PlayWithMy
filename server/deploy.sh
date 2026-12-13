#!/usr/bin/env bash
set -euo pipefail

# PlayWithMyServer deployment script for alwaysdata.com
# Usage: ./deploy.sh

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SSH_TARGET="${SSH_TARGET:-playwithmy@ssh-playwithmy.alwaysdata.net}"
REMOTE_DIR="${REMOTE_DIR:-/home/playwithmy/playwithmy-server}"

echo "==> 1/3 Uploading server files to ${SSH_TARGET}:${REMOTE_DIR} ..."
ssh "${SSH_TARGET}" "mkdir -p '${REMOTE_DIR}'"
rsync -avz --delete \
  --exclude '.venv/' \
  --exclude '__pycache__/' \
  --exclude '*.pyc' \
  --exclude '*.db' \
  --exclude '.env' \
  --exclude '.pytest_cache/' \
  "${SCRIPT_DIR}/" "${SSH_TARGET}:${REMOTE_DIR}/"

echo "==> 2/3 Setting up Python virtualenv and installing dependencies on Alwaysdata ..."
ssh "${SSH_TARGET}" "bash -lc '
  set -euo pipefail
  cd \"${REMOTE_DIR}\"
  if [ ! -d .venv ]; then
    python3 -m venv .venv
  fi
  .venv/bin/pip install --upgrade pip -q
  .venv/bin/pip install -r requirements.txt -q
  echo \"==> 3/3 Running server self-tests (pytest) ...\"
  PYTHONPATH=. .venv/bin/pytest -q tests/test_server.py
'"

echo ""
echo "✅ Deploy finished successfully!"
echo "👉 Now go to Alwaysdata panel -> Web -> Sites -> playwithmy.alwaysdata.net and click RESTART."
echo "👉 Verify: https://playwithmy.alwaysdata.net/health"
echo "👉 Admin:  https://playwithmy.alwaysdata.net/admin"
