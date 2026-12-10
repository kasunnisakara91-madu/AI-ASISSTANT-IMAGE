#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"

echo "=== Starting CHAT LANKA Localhost Server ==="
if ! command -v node >/dev/null 2>&1; then
  echo "[ERROR] Node.js 18+ is required. Install it from https://nodejs.org"
  exit 1
fi

if [ ! -d "node_modules" ]; then
  echo "Installing server dependencies..."
  npm install
fi

npm run local
