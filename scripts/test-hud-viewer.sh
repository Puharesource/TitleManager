#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
staging=$(mktemp -d)
cleanup() {
  if [[ -n ${launcher:-} ]]; then
    kill "$launcher" 2>/dev/null || true
    wait "$launcher" 2>/dev/null || true
  fi
  rm -rf "$staging"
}
trap cleanup EXIT

unzip -q "$1" -d "$staging"
for design in classic ravnborg; do
  (cd "skills/titlemanager-minecraft-config/examples/designs/$design" && zip -qr "$staging/$design.zip" .)
done
if ! node -e 'require("playwright")' 2>/dev/null; then
  npm install --prefix "$staging" --no-save playwright@1.66.0
  "$staging/node_modules/.bin/playwright" install chromium --only-shell
  export NODE_PATH="$staging/node_modules"
fi
touch "$staging/viewer.log"
"$staging"/TitleManager-Viewer-*/Viewer.command -PopenViewer=false >"$staging/viewer.log" 2>&1 &
launcher=$!
for ((i = 0; i < 300; i++)); do
  url=$(awk '/^Open http:\/\/127\.0\.0\.1:/ {print $2; exit}' "$staging/viewer.log")
  if [[ -n "$url" ]]; then
    node scripts/check-hud-viewer.cjs "$url" "$staging"
    exit
  fi
  kill -0 "$launcher" 2>/dev/null || break
  sleep 1
done
cat "$staging/viewer.log" >&2
exit 1
