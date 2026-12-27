# Bukkit and server adapter cleanup (#766)

The first Doctor pass formatted 171 files and left 67 files for manual review. Spotless reports the first blocking lint in each such file. Expanding wildcard imports exposed two further mixed conditions in the icon checks. After review and formatting, repeating the successful pass on the same manifest produced an empty diff. No exclusions, suppressions or thresholds changed.

## Compatibility and correctness

- Only TitleManager's own adapter types and packages use the new spelling, for example `V1P20R2` and `v1p20r2`. CraftBukkit packages, Server version checks and adapter IDs keep `v1_20_R2`. The Shadow archive checks, service descriptors and simulation class loader must agree on the internal names.
- Keep the ten production deprecation warnings. In `BukkitApiRuntimeAdapter`, the Title, two Player list paths and display name use APIs available on older servers. In `PaperComponents`, the display name and prefix fallbacks and Bungee component type cover older capabilities. In `ScoreboardRuntimeSidebar`, the objective name, prefix and suffix use the String API. The MockBukkit test double deliberately overrides and forwards both String Title overloads and the String Actionbar. A replacement needs the corresponding server and Reference packet checks.
- The shared Paper simulation bridge produces two nullability warnings in each of the 1.20.2 and 1.20.4 builds. In `Paper.richList`, the constructor receives null vanilla components and the bridge supplies both Adventure fields before serialization. Retain this packet construction until an alternative has matching bytes on both builds.
- Both asynchronous branches of `CoroutineScopeManager.run` discarded their result. All command and event callbacks return Unit, so the callback signature now says so. Scheduling, cancellation and ownership are unchanged.
- Preserve the original cause of all five translated command failures. These cover Actionbar duration, Countdown argument, state and deadline, and Boss bar activation. Players still see the command's correction.
- Extract the padding transformation from `numericOperation`. Keep width validation at compilation and the sign and fractional digits outside the padding calculation. `ValidatorCliTest` covers invalid widths and `IntegrationScenarioTest` checks the resulting Title.

## Package verification

The JDK 25 startup check used the Shadow JAR first on the classpath, followed by external test dependencies, with project class directories and other project JARs excluded. Loading `RuntimeVersionModuleFactory` through `ServiceLoader` yielded the same 13 legacy and two direct adapter IDs before and after the rename. MockBukkit enabled the packaged plugin and registered `TitleManagerApi`. A separate connection could read `playerinfo` in the newly created `playerinfo.sqlite`. The plugin-only `checkPackagedSqlite` task also passed.

Use the simulation's `TargetTest` for automatic and forced adapter selection, `LegacyHudTest` and `MixedHudTest` for timed Client state, and `SidebarReferenceTest` and `TitleReferenceTest` for independent packet comparisons. The startup check alone cannot establish packet compatibility.

## Remaining detekt findings

The [light-mode inspection](../detekt.md) matched 42 existing complexity findings in this scope against `97b38b43` and found no new issues. The table records the behaviour behind each finding. Keep these paths under their current tests until each can be refactored and verified independently.

| Location | Behaviour to preserve when splitting the branches |
| --- | --- |
| MiniMessageAnimations.parse | Resolve text, variables and animation nodes in line order. |
| MiniMessageAnimations.characterAnimation | Apply effect-specific arguments and retain styled glyphs and Inline elements. |
| CountdownSubCommand.applyOperation | Keep operation-specific arity, clock selection and player scope. |
| ActionbarCommandMessage.resolveActionbar | Preserve precedence between a named message, inline text and flag overrides. |
| BossBarSubCommand.tabComplete | Offer IDs only where the current flags and cursor allow them. |
| BossBarSubCommand.executeCommand | Validate audience and definition before activation. |
| AnnounceSubCommand.executeCommand | Distinguish single-recipient delivery, broadcasts, previews and schedule controls. |
| AnnounceSubCommand.tabComplete | Preserve context-sensitive suggestions as flags consume arguments. |
| AnnouncerConfiguration.resolve | Merge referenced Announcement fields and per-entry overrides. |
| BossBarsConfiguration.validateFrames | Traverse nested files with cycle protection and field-specific errors. |
| BossBarsConfiguration.validate | Keep Countdown, follow and Boss bar type constraints together. |
| CountdownConfiguration.resolve | Check deadline versus duration before resolving milestones. |
| FormattingDiagnostics.formattingWarnings | Maintain path context across configuration and animation files. |
| MessageFields.resolve | Preserve omitted fields and separate delays for each display. |
| BarFields.resolve | Resolve a reference or inherited definition before applying local overrides. |
| NamedIcons.compile | Keep source-specific validation and dynamic variable checks. |
| OfflineValidation.validateCopy | Preserve the temporary workspace, conversion ordering and failure cleanup. |
| OfflineValidation.checkGraphics | Distinguish unsupported graphics from available fallbacks by version. |
| RuntimeConfigurationValidator.inspect | Require capabilities only for configured features. |
| RuntimeConfigurationValidator.inspectPlaceholders | Follow nested aliases safely and propagate defaults to single expressions. |
| RuntimeConfigurationValidator.configuredTextValues | Preserve the source path and usage for each display field. |
| TextConversion.convertText | Preserve author formatting and skip unsafe conversions. |
| ValidatorCli.printReadable | Keep exit status, warnings and correction details aligned. |
| WelcomeConfiguration.resolve | Resolve inheritance before validating enabled variants and weights. |
| BossBarActivations.configure | Preserve active ownership across changes to configured bars. |
| BossBarActivations.configureFollowers | Reconcile Countdown links without duplicating listeners. |
| PlayerContext.playLiveTitle | Coordinate Title and Subtitle frames on the same timeline. |
| PlayerContext.startLegacyPlayerList | Preserve independent header and footer updates and refreshes. |
| PlayerContext.startSidebar | Retain row order and update cadence for each layout. |
| PlayerContext.update (Actionbar timer) | Check ownership before resuming, refreshing or expiring a display. |
| PlayerWelcomes.greet | Preserve per-player selection, timing and delayed delivery. |
| CountdownPlaceholder.value | Keep state-specific fallbacks and time formatting. |
| PlaceholderPipeline.evaluate | Distinguish missing inputs from failed transformations and outer defaults. |
| PlaceholderPipeline.compilePipeline | Preserve argument order and alias and fallback validation. |
| TitleManagerPlugin.enablePlugin | Preserve configuration, provider selection and service startup order. |
| HudFormatting.delivery | Apply version and surface fallbacks before reporting degraded output. |
| HudTextFormat.resolve | Distinguish closing tags from opening tags with arguments. |
| UpdateService.compareTo | Keep numeric ordering and prerelease precedence. |
| ConfigurationHelp.configurationHelp | The test generator maps keys to field-specific help. Check generated guidance after changing the mapping. |
| ConfigurationSchemas.schema | Preserve descriptor kinds and nested schema structure. |
| ConfigurationSchemas.propertySchema | Preserve annotations, units and optional fields. |
| DynamicHudGuide.variables | The guide assigns examples and explanations to registered values. Keep them synchronized. |

## Performance

This batch adds no new HUD work. Existing Scenario coverage checks rendering, packet counts, refresh timing and Client state. No new benchmark case is needed for renaming classes, clarifying existing predicates, retaining an exception on an invalid command or moving a padding branch into a helper. The [runtime PR requirements](../agents/performance.md) still apply to the combined candidate, including the full Gradle check, six shuffled CPU and memory runs per revision and repeated alternating 100-player Standard Paper profiles.
