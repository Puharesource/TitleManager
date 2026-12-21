#!/bin/sh
set -eu
cd "$(dirname "$0")"
version=$(sed -n 's/^titleManagerCoreVersion=//p' ../gradle.properties)
core=../modules/core/build/dist/js/productionLibrary
sh import-hud.sh
# Copy the same standalone ES module and declarations installed by browser consumers.
unzip -jo "../build/distributions/titlemanager-browser-$version.zip" '@titlemanager/sidebar/*' \
  -d "vendor/sidebar-$version"
cp "$core/TitleManager-modules-core.d.mts" "vendor/core-$version.d.mts"
for route in core bukkit javadoc; do
  case "$route" in
    core) folder=core/build/dokka/html ;;
    bukkit) folder=bukkit/api/build/dokka/html ;;
    javadoc) folder=bukkit/api/build/dokka/javadoc ;;
  esac
  output="$PWD/vendor/$route-$version.zip"
  rm -f "$output"
  (cd "../modules/$folder" && test -f index.html && zip -q -X -r "$output" .)
done
