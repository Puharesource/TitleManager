#!/bin/sh
set -eu
cd "$(dirname "$0")"
version=$(sed -n 's/^titleManagerCoreVersion=//p' ../gradle.properties)
core=../minecraft/core/build/dist/js/productionLibrary
sh import-hud.sh
# Copy the same standalone ES module and declarations installed by browser consumers.
unzip -jo "../build/distributions/titlemanager-browser-$version.zip" '@titlemanager/sidebar/*' \
  -d "vendor/sidebar-$version"
cp "$core/TitleManager-minecraft-core.d.mts" "vendor/core-$version.d.mts"
for route in core bukkit javadoc; do
  case "$route" in
    core) folder=minecraft/core/build/dokka/html ;;
    bukkit) folder=platforms/bukkit/api/build/dokka/html ;;
    javadoc) folder=platforms/bukkit/api/build/dokka/javadoc ;;
  esac
  output="$PWD/vendor/$route-$version.zip"
  rm -f "$output"
  (cd "../$folder" && test -f index.html && zip -q -X -r "$output" .)
done
