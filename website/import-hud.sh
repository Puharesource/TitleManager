#!/bin/sh
set -eu
cd "$(dirname "$0")"
version=$(sed -n 's/^titleManagerCoreVersion=//p' ../gradle.properties)
# The viewer distribution already includes core. Bundle the pair once, without the viewer shell.
bun build --target=browser --minify --outfile "vendor/hud-$version.mjs" hud-entry.js
