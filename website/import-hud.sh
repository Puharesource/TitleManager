#!/bin/sh
set -eu
cd "$(dirname "$0")"
version=$(sed -n 's/^titleManagerCoreVersion=//p' ../gradle.properties)
# The shared HUD client already includes core. Bundle the pair once.
bun build --target=browser --minify --outfile "vendor/hud-$version.mjs" hud-entry.js
