#!/usr/bin/env bash
# write endpoint + token into DOOM-CC's private files (debuggable app → run-as). usage: ./push-config.sh <adb-serial> <endpoint-url>
set -euo pipefail
cd "$(dirname "$0")"
SERIAL=${1:?adb serial required (e.g. 10.0.0.3:5555)}; EP=${2:?endpoint required (e.g. http://10.0.0.2:9666/session)}
TOK=$(cat server/token)
printf '{"endpoint":"%s","token":"%s"}' "$EP" "$TOK" | adb -s "$SERIAL" shell "run-as cc.doom.app sh -c 'mkdir -p files && cat > files/config.json'"
echo "config written to $SERIAL (endpoint $EP, token not shown)"
