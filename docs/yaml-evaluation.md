# Can loading and migration share a YAML engine?

**Keep strict typed loading and a separate node editor.** The [#773](https://github.com/Puharesource/TitleManager/issues/773) experiment found that both can use the SnakeYAML Engine KMP dependency already shipped with Kaml. Only the JVM SnakeYAML runtime dependency is a candidate for removal. Keep the existing implementation for now. This experiment changes no shipped code, dependencies or defaults.

A map reader accepts a misspelled field. Re-encoding a typed model drops comments, changes quotes and can write an omitted property as `null`. These approaches lose information needed for [inheritance](adr/0025-share-definitions-across-authoring-formats.md) and [migration](adr/0026-version-configuration-independently-of-releases.md). The KMP node API retained the heading and quote style in the tested documents.

## Reproduce

Use Git, tar, Python 3.11+ and JDK 25 on `PATH`. From the repository root, run the [comparison](../scripts/yaml/compare.py) against the measured commit.

```sh
python3 scripts/yaml/compare.py 1c894f19f7052873ed35cc57997a5da4b8cb83ea
```

The first run needs Gradle, Kotlin/JS, Node and Yarn dependencies. Add `--offline` to pass Gradle's offline flag after warming the caches. The tests use local documents and require no live Minecraft server. Omit the revision to compare two copies of `HEAD`. Update the [experimental patch](../scripts/yaml/shared-engine.patch) if the application has moved since this measurement. The script uses temporary archives and ignores uncommitted changes to the application. It prints the distribution comparison, proposed file and per-process medians, then removes both builds.

- **Current** uses Kaml 0.104.0 for typed loading and JVM SnakeYAML Engine 3.2 for legacy maps and edits.
- **Shared** keeps Kaml and promotes its existing SnakeYAML Engine KMP 4.0.1 dependency to a direct dependency. The disposable build switches the 2.x reader and the Sidebar, Announcement, Welcome and text converters to KMP. JVM SnakeYAML stays on the test classpath for schema generation and validation. The external [Java consumer](../scripts/yaml/Probe.java) runs against each shaded JAR alone so a test dependency cannot hide a missing runtime class.

## What changed for authors?

Both builds passed all 435 Bukkit plugin tests with none skipped and the [timed Sidebar conversion test](../testing/hud-simulation/src/test/kotlin/SidebarConversionTest.kt). The packaged consumer compared the resulting file trees byte for byte. The CLI comparison checked exit codes and error lists.

| Input or operation | Observed in both builds |
| --- | --- |
| Fresh install | The bundled Sidebar had ten rows and hidden scores. |
| Structured Sidebar with scores on | A world with an explicit `showScores: false` hid scores. An empty world inherited visible scores. |
| 2.x `config.yml` | A disabled Sidebar remained disabled. The two lines kept their order. The original and `config.yml.legacy-backup` matched the source exactly. |
| Unknown Sidebar field, malformed legacy sequence, duplicate legacy key | Each exited 1 without writing files. Errors named the unknown property, the sequence location at line 1 column 13, or the duplicate key. |
| Multiline Sidebar with named worlds | Ordinary load and preview left the source intact. Apply matched the preview. Rows read Top, blank, Bottom. The main layout hid scores, Arena kept its legacy visible scores and the shop remained disabled. |
| Formatting and backups | Both retained the header, single-quoted title, inline title comment and flow-style world mappings. Both dropped the comment attached to the replaced `content` block. Neither created a backup on explicit 3.x Sidebar apply. These two limitations remain for migration work. |
| Simulated 1.20.4 Client | Before and after conversion, Alice saw the same repeated and blank rows, colours, custom value and animation change from First at tick 5 to Next at tick 15. The disabled world cleared the Sidebar. Reapplying made no edit. |

The [portable checks](../scripts/yaml/PortableTest.kt) passed on JVM and Kotlin/JS under Node. They exercised legacy maps, a small serializable Sidebar model, multiline text, named worlds, omissions, unknown fields and a comment-preserving node round trip. The full plugin models, filesystem operations, semantic validation and HUD simulation ran on JVM only. Browser, native, live provider availability and actual server delivery remain unverified.

## Cost and decision

Measured on Apple M5 Pro, macOS 27.2.1, Temurin 25.0.5.1+2 and Gradle 9.9.4. The shaded release JAR fell from **25,244,925 to 24,915,757 bytes**, saving 329,168 bytes (1.30%). The [distribution report's package accounting](../.github/scripts/distribution.py) attributed 258,770 fewer compressed bytes to JVM SnakeYAML, 68,762 fewer to ZIP overhead and 3,361 fewer to resources. TitleManager classes grew by 1,725 bytes. The only removed shipped dependency was `org.snakeyaml:snakeyaml-engine:3.2`. No dependencies were added to the release. Kaml, KMP, Okio and URL encoder remained packaged.

Each pair used two fresh Java processes with 10 warmups and 21 measured iterations each. Each value is the median elapsed time in milliseconds per operation. Load constructs the complete configuration from existing files. Preview runs the offline Sidebar conversion including temporary copies, validation, reloading and cleanup. It excludes applying the edit. The operations run during configuration work and scale with document size and layout count.

| Pair and order | Current load | Shared load | Current preview | Shared preview |
| --- | ---: | ---: | ---: | ---: |
| 1 current first | 1.737 | 1.735 | 21.367 | 22.577 |
| 2 shared first | 1.890 | 1.788 | 21.314 | 20.282 |
| 3 current first | 1.751 | 1.869 | 21.142 | 22.311 |
| 4 shared first | 1.688 | 1.766 | 22.722 | 21.043 |

Timing ranges overlap. With concurrent builds a repeat produced preview medians of 25.859–37.158 ms current and 24.930–34.117 ms shared. Filesystem load and JVM warmup limit interpretation. These results establish no speed advantage. Startup, allocations, retained memory and server ticks were outside this non-runtime evaluation.

Sharing one engine reduces shipped code and removes one runtime version to track. It couples edits to Kaml's engine version and requires a stream writer and replacement of read-only node lists. The prototype copies lists on each insertion, so large named maps could incur quadratic copying. Before adopting it, batch those edits, exercise large maps and aliases, review notices and rerun the [runtime comparisons](agents/performance.md). Keep the node editor isolated from the presentation engine.
