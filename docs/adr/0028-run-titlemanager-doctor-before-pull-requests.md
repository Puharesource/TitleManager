# Run TitleManager Doctor before pull requests

TitleManager squash-merges pull requests. Run one initial repository-wide cleanup to establish consistent formatting and resolve existing findings. After that, run automatic cleanup immediately before opening a PR, including a draft, and limit it to the files changed by that PR across all its commits.

## Initial cleanup

Start with the [tooling review](../tooling-review.md). Pin the tools, confirm that they can analyse the intended source sets and run them across all maintained sources. Separate mechanical formatting from changes that require judgement. Review remaining findings individually. Never silence a failed import or generate a blanket baseline to get a passing result.

Exclude generated files, vendored code, wrappers, lockfiles and byte-sensitive fixtures from automatic edits. Preserve significant whitespace in animations, translations, YAML and Markdown. A second formatting pass over the same inputs must produce no diff.

## Subsequent pull requests

Use the merge base of the actual target branch and the proposed head. Include added and modified files and the destinations of renames. Deletions can affect checks but have nothing to format. Include intended pending changes in local preparation and protect unrelated work. If the base cannot be established, report the problem and leave files untouched.

Run the scoped fix pass once, inspect the diff, then verify the resulting candidate in read-only mode. Fail on new violations, failed checks or missing required evidence. CI verifies without rewriting files. Later PR updates need fresh verification of the changed candidate. Ordinary commits, pushes and ready-to-commit handoffs do not trigger automatic cleanup. Explicit Doctor requests remain available.

The file limit applies to cleanup. A shared dependency or public API change may require wider checks without expanding the set of writable files. Keep `./gradlew check` for every PR and the [CPU, memory and Standard Paper comparisons](../agents/performance.md) for runtime PRs. Use the final candidate for performance evidence.

## Tool responsibilities

Use EditorConfig, Spotless and ktlint for Kotlin formatting. Keep detekt as the primary Kotlin analyzer. [Qodana was retired](../tooling-review.md#qodana) after incomplete imports. Retire the unused Kover declaration and Sonar configuration in the 3.0.0 cleanup. The maintainer confirmed the cleanup after the [Sonar review](../tooling-review.md#sonar) found no repository integration.

Keep the executable checks in the repository so local and CI results agree. The TitleManager Doctor skill selects the scope and mode, explains findings and reports unavailable checks. It must not suppress diagnostics, lower thresholds or update baselines automatically.
