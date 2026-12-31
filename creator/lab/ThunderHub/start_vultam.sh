#!/usr/bin/env bash
set -euo pipefail

# Entrypoint directo para contenedores Pterodactyl / Vultam Python
APP_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$APP_DIR"

export THUNDERHUB_DATA_DIR="${THUNDERHUB_DATA_DIR:-$APP_DIR/data}"
export THUNDERHUB_HOST="${THUNDERHUB_HOST:-0.0.0.0}"
export THUNDERHUB_PORT="${SERVER_PORT:-${THUNDERHUB_PORT:-8080}}"

if [ -f "requirements.txt" ]; then
  python3 -m pip install --user --quiet -r requirements.txt || true
fi

exec python3 -m uvicorn app.main:app \
  --host "$THUNDERHUB_HOST" \
  --port "$THUNDERHUB_PORT" \
  --proxy-headers \
  --forwarded-allow-ips "*"
