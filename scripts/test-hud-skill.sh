#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
staging=$(mktemp -d)
trap 'rm -rf "$staging"' EXIT
skill=titlemanager-minecraft-config
if [ "$#" -gt 0 ]; then
  # The release ZIP is the CLI source, independent of the current branch.
  HUD_RELEASE_ASSETS=$(cd "$1" && pwd)
  export HUD_RELEASE_ASSETS
  node --test docs/site/scripts/hud-chat.test.mjs
  unzip -q "$HUD_RELEASE_ASSETS/$skill.zip" -d "$staging/project"
  source_dir="./$skill"
  expected="$source_dir"
else
  mkdir "$staging/source"
  cp -R skills .agents "$staging/source/"
  source_dir="$staging/source"
  expected="$source_dir/skills/$skill"
fi

mkdir -p "$staging/project"
cd "$staging/project"
DISABLE_TELEMETRY=1 npx --yes skills@1.11.0 add "$source_dir" --skill "$skill" --agent codex --copy --yes
test "$(ls .agents/skills)" = "$skill"
diff -r "$expected" ".agents/skills/$skill"
test -s ".agents/skills/$skill/references/configuration.md"
test -s ".agents/skills/$skill/examples/welcome-title.yml"
