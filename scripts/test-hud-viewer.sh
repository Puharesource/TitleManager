#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
staging=$(mktemp -d)
cleanup() {
  if [[ -n ${launcher:-} ]]; then
    kill "$launcher" 2>/dev/null || true
    wait "$launcher" 2>/dev/null || true
  fi
  # Gradle cancels its JavaExec child and flushes the project cache asynchronously.
  if [[ -n ${url:-} ]]; then
    for ((i = 0; i < 30; i++)); do
      curl -sf --max-time 1 "$url" >/dev/null || break
      sleep 1
    done
    if curl -sf --max-time 1 "$url" >/dev/null; then
      echo "Launcher exited but the Viewer is still listening." >&2
      exit 1
    fi
  fi
  if [[ -n ${launcher:-} ]]; then sleep 2; fi
  node -e 'require("node:fs").rmSync(process.argv[1], {recursive: true, maxRetries: 5})' "$staging"
}
trap cleanup EXIT

unzip -q "$1" -d "$staging"
(cd skills/titlemanager-minecraft-config/examples/rich-text && zip -qr "$staging/rich-text.zip" .)
cat > "$staging/icons.yml" <<'YAML'
icons:
  gem:
    atlas: 'minecraft:items'
    sprite: "minecraft:item/diamond"
    fallback: 'Diamond'
  portrait: {head: '%{player}', fallback: 'Face'}
YAML
(cd "$staging" && zip -q rich-text.zip icons.yml)
(cd skills/titlemanager-minecraft-config/examples/dispatch && zip -qr "$staging/dispatch.zip" .)
for design in classic ravnborg; do
  (cd "skills/titlemanager-minecraft-config/examples/designs/$design" && zip -qr "$staging/$design.zip" .)
done
(cd skills/titlemanager-minecraft-config/examples/boss-bars && zip -qr "$staging/boss-bars.zip" .)
mkdir -p "$staging/shadows"
cat > "$staging/shadows/welcome-title.yml" <<'YAML'
textFormat: minimessage
delayMilliseconds: 0
title: '<shadow:#33669980>L<font:hud:icons><!shadow>★</!shadow></font>R</shadow>'
subtitle: '<shadow:#000000FF><gradient:red:gold>Go</gradient><st><!shadow>--</!shadow></st></shadow>'
YAML
(cd "$staging/shadows" && zip -q "$staging/shadows.zip" welcome-title.yml)
mkdir -p "$staging/objects"
cat > "$staging/objects/sidebar.yml" <<'YAML'
textFormat: minimessage
title: Inventory
rows:
  - {text: 'L<bold><sprite:item/diamond></bold>R', value: '<!shadow><head:%{player}></!shadow>'}
  - {text: '<sprite:block/stone><sprite:item/emerald>', value: '<head:%{player}:false>'}
YAML
(cd "$staging/objects" && zip -q "$staging/objects.zip" sidebar.yml)
mkdir -p "$staging/welcome"
cat > "$staging/welcome/welcome.yml" <<'YAML'
selection: sequential
variants:
  first: {actionbar: Start}
  community: {actionbar: Invite}
YAML
(cd "$staging/welcome" && zip -q "$staging/welcome.zip" welcome.yml)
mkdir -p "$staging/sidebar/animations"
echo 'usingConfig: true' > "$staging/sidebar/advanced.yml"
cat > "$staging/sidebar/sidebar.yml" <<'YAML'
title: Stats
updateIntervalMilliseconds: 100
rows:
  - { text: "&bPlayer", value: "%{name}" }
  - ""
  - { text: Ping, value: "${latency}", fallback: "Latency=%{ping}" }
  - { value: "&6&lplay.example.com" }
YAML
printf '[0;20;0]&a9\n[0;20;0]&a1234\n' > "$staging/sidebar/animations/latency.txt"
(cd "$staging/sidebar" && zip -qr "$staging/sidebar.zip" .)
if ! node -e 'require("playwright")' 2>/dev/null; then
  npm install --prefix "$staging" --no-save playwright@1.66.0
  "$staging/node_modules/.bin/playwright" install chromium --only-shell
  export NODE_PATH="$staging/node_modules"
fi
touch "$staging/viewer.log"
launchers=("$staging"/TitleManager-Viewer-*/Viewer.command)
if [[ ${#launchers[@]} -ne 1 || ! -x ${launchers[0]} ]]; then
  echo "Expected exactly one executable Viewer.command in the archive." >&2
  exit 1
fi
"${launchers[0]}" -PopenViewer=false >"$staging/viewer.log" 2>&1 &
launcher=$!
for ((i = 0; i < 900; i++)); do
  url=$(awk '/^Open http:\/\/127\.0\.0\.1:/ {print $2; exit}' "$staging/viewer.log")
  if [[ -n "$url" ]]; then break; fi
  kill -0 "$launcher" 2>/dev/null || break
  sleep 1
done
if [[ -z "$url" ]]; then
  cat "$staging/viewer.log" >&2
  exit 1
fi
node scripts/check-hud-viewer.cjs "$url" "$staging"
