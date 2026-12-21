# TitleManager 3.0.0 architecture

TitleManager 3.0.0 aims to let applications reuse presentation features and let Minecraft servers share HUD behaviour across platforms. This document describes the target architecture. The [glossary](../GLOSSARY.md) defines the terms used across the libraries, plugin and tools.

## Where a feature belongs

Follow the arrows from a consumer to the libraries it uses. Each application can start at the layer it needs.

```text
Other game ─────────────────────────────────────────────► Engine
Minecraft preview ───────────────────────► Minecraft ───► Engine
Server application ──► Platform adapter ─► Minecraft ───► Engine
```

| Responsibility | Example | Decision |
| --- | --- | --- |
| Engine | Apply a gradient to styled text at a supplied time | [Rich text](adr/0017-animate-structured-rich-text.md), [playback](adr/0018-let-hosts-drive-playback.md) |
| Minecraft | Decide which Sidebar rows are visible and how they are ordered | [Display behaviour](adr/0015-separate-presentation-from-minecraft-displays.md) |
| Platform adapter | Route delivery to the current player connection using supported server APIs | [Capabilities](adr/0024-compose-minecraft-platforms-from-capabilities.md) |
| Application | Select features, supply resources and own startup and shutdown | [Embedding](adr/0022-support-installed-and-embedded-minecraft-runtimes.md), [ownership](adr/0023-scope-resources-to-their-owners.md) |

The [repository layout](adr/0020-organize-titlemanager-by-dependency-direction.md) follows these boundaries. The [published libraries](adr/0021-publish-coordinated-titlemanager-libraries.md) let consumers use a single feature or an aggregate.

## Engineering workflow

The [initial cleanup](cleanup/README.md) is complete. [TitleManager Doctor](adr/0028-run-titlemanager-doctor-before-pull-requests.md) runs automatic cleanup just before opening a PR and touches only files changed in that PR. Squashed commits are reviewed together. Verification can cover dependent modules without rewriting their sources.

Use the [shipped dependency policy](adr/0027-measure-the-cost-of-shipped-dependencies.md) to decide which libraries each distribution needs. The [tooling review](tooling-review.md) records the starting measurements and scanner trials.

Run the [public contract checks](contracts.md) when changing module dependencies, publications or public signatures. The current ABI snapshots cover pre-release APIs.

## Follow a Sidebar from author to player

1. An author writes YAML, supplies JSON or uses a language API. The Minecraft library resolves the same immutable Sidebar Definition from equivalent inputs. Validation reports missing references separately from checks that require a live server.
2. The engine can share preparation across players. Each active Instance has its own inputs and lifetime. A change to Alice's balance updates the affected content without disturbing Bob's session.
3. Minecraft determines the visible rows, order and values. A preview draws that state from sample data. On a server, the adapter chooses a supported delivery path and checks the current connection and Display session before writing.
4. The backend server owns the HUD. A proxy can supply network information. Plugins using the installed service share coordination. An embedded runtime can operate independently, with coordination limited to its own requests.
5. Closing Alice's old session leaves its replacement intact. Disconnecting releases connection state. A configuration reload preserves unrelated programmatic work.

## Installed runtime and reload

The installed plugin validates one candidate and retains the accepted animation sources for deferred playback. A failed candidate leaves existing sessions and future joins on the previous design. The plugin owns the adapter, player connections and storage, workers, installed service and input subscriptions until their respective lifetimes end. A successful reload replaces configured displays affected by the changed inputs. It keeps Countdown clocks ahead of the displays that sample them on each tick.

[TitleManagerPlugin](../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/plugin/TitleManagerPlugin.kt) constructs these services once per enable. Each connection receives the current settings on reload. Unchanged Sidebar and Player list content can reuse their caches. Integration providers are lazy so the packaged validator can register placeholders without loading Bukkit classes.

The [runtime isolation tests](../apps/bukkit-plugin/src/test/kotlin/IndependentRuntimesTest.kt) check that two hosts can use the same Bukkit scheduler and that a failed startup only withdraws its own services. Run the [lifecycle probe](../scripts/contracts/runtime/README.md) to compare startup, reload and retained resources. Run the [tournament Scenarios](../testing/hud-simulation/src/test/kotlin/TournamentReloadTest.kt) to verify deadlines, packet counts, shared frames and late joins.

## What stays compatible throughout 3.x

The first stable 3.0.0 release establishes the baseline. Protect source and applicable binary compatibility for consumer APIs, extension contracts and the types they expose. Keep feature services separate from the interfaces third parties implement. Mark experimental contracts explicitly.

Preserve the behaviour of existing designs across upgrades. Configuration versions and explicit grammar choices govern incompatible syntax changes. For example, installing a namespaced animation cannot change the meaning of an existing animation argument.

## What should survive a change

These are design checks for future work. Each describes an observable outcome.

| Change | Expected outcome |
| --- | --- |
| A game adds a top-right quest panel | It supplies its own layout and icons. Text animation works without a Minecraft dependency or a new engine display type. |
| A native editor opens two designs with different providers for the same name | Each preview resolves its own values. Seeking one timeline leaves the other unchanged. Closing one preview leaves their shared scheduler usable. |
| A platform can send Titles but has no Sidebar | Its adapter can run Title tests without implementing a dummy Sidebar. Callers can discover the missing capability and receive a diagnostic if they request it. |
| A player moves regions while a delivery is queued, then reconnects | Work follows the correct execution context while connected. The old connection cannot write to the new one. |
| A server reloads its Welcome during a tournament | An unrelated programmatic Countdown retains its deadline. A failed validation leaves the running design intact. |
| An extension adds an effect | Existing names retain their meanings. Previously compiled consumers and providers still work, and existing source still compiles. |
| An author migrates an older Sidebar | The same rows appear in the same order with the same score visibility, even when the new syntax lists them in reverse order. |

Use the [API compatibility rules](adr/0016-define-stable-consumer-and-extension-contracts.md) and [extension ownership rules](adr/0019-scope-extensions-to-an-engine.md) for code. Use the [authoring model](adr/0025-share-definitions-across-authoring-formats.md) and [format version rules](adr/0026-version-configuration-independently-of-releases.md) for saved designs.

## Evidence required for stable 3.0.0

The [candidate verification report](candidate.md) records the tested revisions, artifacts, known limits and proposed compatibility baseline. These checks cover the pre-release candidate. The first stable release still needs its own [immutable fixture](contracts.md#compare-against-a-released-jvm-fixture).

- [x] Run a [standalone quest panel](../engine/animation/README.md#run-the-standalone-game) that uses the engine to animate its own display without Minecraft dependencies.
- [x] Verify supported Minecraft formatting against Adventure on every supported Minecraft target.
- [x] [Compare playback on macOS ARM64, JVM and Chromium](contracts.md#compare-playback-on-macos-arm64-jvm-and-chromium) using the same inputs and supplied times.
- [x] Run the [platform compatibility suite](../testing/platform-conformance/README.md) against an independent in-memory implementation without Bukkit or NMS. Retain separate [packet verification](adr/0002-verify-packet-generation-independently-of-titlemanager.md) for server adapters.
- [x] Run an [embedded Bukkit integration](../scripts/contracts/embedded/README.md) without the TitleManager plugin installed. Verify that disabled services stay inactive and shutdown leaves borrowed resources usable.
- [x] Build an [external animation](../engine/animation/README.md#register-and-test-extensions) using only published extension contracts. Register it, play it and remove it without changing existing name resolution.
- [x] Run previously compiled Java and Kotlin consumers and extensions against the packaged candidate, then recompile their source. Record and replay the proposed baseline for future 3.x comparisons.
- [x] Exercise existing configurations, migration previews, conflicting filenames and both expression grammars. Compare the resulting HUD behaviour and verify that failed validation preserves the active design.
- [x] Meet the [performance requirements](agents/performance.md), including exact Scenario counts, CPU and memory comparisons and the 100-player Standard Paper profile for runtime changes.
- [x] Demonstrate that CI enforces dependency direction, package ownership, stable API checks and resolution of published artifacts from outside the repository.
- [x] Show the JAR size and dependency changes against the PR target. Verify that optional dependencies stay out of consumers that do not request them.
- [x] [Verify](../scripts/doctor/test_doctor.py) that Doctor leaves an ordinary commit alone and cleans only the PR's changed files across multiple commits. Confirm that read-only verification leaves the worktree unchanged.
