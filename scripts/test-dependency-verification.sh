#!/usr/bin/env bash
# Resolve the reviewed release, then replay altered bytes under the same coordinates.
set -euo pipefail

cd "$(dirname "$0")/.."
project=$(mktemp -d)
trap 'rm -rf "$project"' EXIT
mkdir "$project/gradle"
cp gradle/verification-metadata.xml "$project/gradle/"
echo "rootProject.name = 'verification-probe'" > "$project/settings.gradle"
cat > "$project/build.gradle" <<'GRADLE'
repositories {
    if (project.hasProperty("replay")) {
        maven {
            url = uri("repo")
            metadataSources { artifact() }
        }
    } else {
        mavenCentral()
    }
}
configurations { probe }
dependencies { probe("org.xerial:sqlite-jdbc:3.55.0.0") { transitive = false } }
tasks.register("resolve", Copy) {
    from configurations.probe
    into project.hasProperty("replay") ? "replay" : "repo/org/xerial/sqlite-jdbc/3.55.0.0"
}
GRADLE

./gradlew -p "$project" resolve
printf 'unexpected change' >> "$project/repo/org/xerial/sqlite-jdbc/3.55.0.0/sqlite-jdbc-3.55.0.0.jar"
if ./gradlew -p "$project" --offline -Preplay resolve > "$project/log" 2>&1; then
  echo "Gradle accepted the changed JDBC artifact" >&2
  exit 1
fi
if ! grep -q 'Dependency verification failed' "$project/log" || ! grep -q 'sqlite-jdbc-3.55.0.0.jar' "$project/log"; then
  cat "$project/log" >&2
  exit 1
fi
echo "Gradle rejected the changed JDBC artifact"
