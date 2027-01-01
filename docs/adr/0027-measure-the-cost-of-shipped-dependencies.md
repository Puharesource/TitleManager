# Measure the cost of shipped dependencies

The [dependency audit](../tooling-review.md) found an unused image library in the plugin and a database driver that accounted for nearly half its download size. Check the packaged artifact as well as the dependency graph. A large library can justify its cost in one distribution while being unnecessary for another.

## Choosing a dependency

Identify the required behaviour, available platform or standard-library operations, supported targets and transitive dependencies. Prefer a small local implementation for a narrow operation we can test thoroughly. Include maintenance and correctness in the comparison. Replacing a database, parser or Unicode implementation requires evidence that the alternative preserves its behaviour.

Compare compressed artifact size and report added or removed dependencies against the PR target. Explain unexpected growth and calibrate budgets from measured releases. Measure startup, CPU, allocations, retained memory and tick cost separately where relevant under the [performance requirements](../agents/performance.md). Fewer bytes on disk alone cannot establish faster execution.

## Boundaries for 3.0.0

- Remove unused Commons Imaging and narrow the Shadow packaging rules. Verify the resulting archive, notices and runtime behaviour.
- Replace Koin with explicit construction throughout TitleManager, including the standalone plugin. Keep each runtime's state independent.
- Put persistence behind a storage contract. [Consolidate installed plugin state in SQLite](0030-consolidate-installed-plugin-state-in-sqlite.md) and let embedded hosts omit it. Require migration and durability tests before changing storage implementations.
- Keep basic text, colour and deterministic animation evaluation usable without coroutines. Allow runtime orchestration and optional adapters to use them.
- Keep [i18n4k](../localization.md) in the Bukkit application. The experimental generator saved space but could miss invalid translations. Keep command translations independent of number and date formatting. Defer expanding the translation catalogue until after 3.0.0.
- Keep the [shared YAML reader](../yaml-evaluation.md) and preserve strict validation, comments and migration behaviour.

## Maintenance

Provide one documented command for an agent to [review dependencies](../dependency-review.md). Report available upgrades, potentially unused or duplicate dependencies, transitive changes, packaged size differences and verification coverage. Identify changes in the resolved revision, repository and digest of legacy Minecraft artifacts. Leave upgrades, removals and checksum approvals to explicit review.

Retire completed experiments once their useful regression cases run in the maintained test suite. Keep the results and links to the original revisions so someone can reproduce the comparison without maintaining a second implementation.
