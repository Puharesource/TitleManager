# Check or format selected Kotlin files

Run these commands from the repository root with the usual JDK and Gradle wrapper.
The isolated build runs Spotless and ktlint without configuring the plugin, servers
or web projects. Enable EditorConfig in your IDE to use the same Kotlin style.
Keep web formatting with the existing Vite Plus commands.

Choose the exact files to check. This example selects the formatter's two scripts.

```sh
scope=$(mktemp)
printf '%s\0' scripts/formatting/build.gradle.kts scripts/formatting/settings.gradle.kts > "$scope"
./gradlew -p scripts/formatting spotlessCheck "-PformatFiles=$scope"
```

To fix just those files, keep the same scope, inspect the diff and check again.

```sh
./gradlew -p scripts/formatting spotlessApply "-PformatFiles=$scope"
git diff -- scripts/formatting
./gradlew -p scripts/formatting spotlessCheck "-PformatFiles=$scope"
rm "$scope"
```

Use the scoped command above even if Spotless prints a shorter suggestion.
Review remaining lint findings by hand. Keep [automatic fixes](../../docs/adr/0028-run-titlemanager-doctor-before-pull-requests.md)
for PR preparation after the initial cleanup. CI uses the read-only check.

## Doctor interface

Pass an absolute path to a UTF-8 file containing NUL-separated, repository-relative
Git paths, as produced by `git ls-files -z`. Select existing files only. Both tasks
require the manifest. An empty file selects nothing. The build rejects missing
Kotlin inputs, absolute paths, path traversal and symlinks before running Spotless.

Only `.kt` and `.gradle.kts` files outside the [excluded directories](excluded-directories.txt)
are eligible. Each excluded name matches a complete directory segment at any depth.
Animations, translations, YAML, Markdown, wrappers, lockfiles and web sources stay
outside the formatter. Use `python3 scripts/formatting/test_formatting.py` to verify
read-only failures, scoped fixes, exclusions and repeatability in disposable directories.
