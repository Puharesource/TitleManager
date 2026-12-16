#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
staging=$(mktemp -d)
trap 'rm -rf "$staging"' EXIT
skill=titlemanager-minecraft-config
mkdir "$staging/source" "$staging/project"
cp -R skills .agents "$staging/source/"
(
  cd "$staging/project"
  DISABLE_TELEMETRY=1 npx --yes skills@1.11.0 add "$staging/source" --skill "$skill" --agent codex --copy --yes
  test "$(ls .agents/skills)" = "$skill"
  diff -r "$staging/source/skills/$skill" ".agents/skills/$skill"
  test -s ".agents/skills/$skill/references/configuration.md"
  test -s ".agents/skills/$skill/examples/welcome-title.yml"
)
