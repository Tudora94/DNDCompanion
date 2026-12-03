#!/usr/bin/env bash
# Runs the portal (sign-in, landing page, account deletion) in Chromium against a mock API. Needs Python 3, Node and Playwright
# (npm install playwright && npx playwright install chromium). Screenshots go to $SHOTS (default: a temp folder).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
PORT="${PORT:-8765}"
SHOTS="${SHOTS:-$(mktemp -d)}"
python3 "$HERE/mock_server.py" "$HERE/../site" "$PORT" &
SERVER=$!
trap 'kill $SERVER' EXIT
sleep 1
node "$HERE/flow.test.js" "$PORT" "$SHOTS"
echo "Screenshots: $SHOTS"
