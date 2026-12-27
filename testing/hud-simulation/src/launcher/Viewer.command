#!/bin/sh
set -eu
cd "$(dirname "$0")"
exec sh gradlew --max-workers=3 --console=plain openViewer "$@"
