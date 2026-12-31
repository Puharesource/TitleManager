# Validate a configuration offline

Use **Java 25 or later** and the plugin JAR from the [GitHub release](https://github.com/Puharesource/TitleManager/releases) you intend to deploy. Releases with this command run the validator directly, without a Minecraft installation, extra libraries or a source checkout. Rename the downloaded JAR to `TitleManager.jar` for this example.

```sh
mkdir candidate
echo 'updateInterval: 50ms' > candidate/player-list.yml
java -jar TitleManager.jar ./candidate
```

For an existing installation, pass `./plugins/TitleManager` instead. Use the plugin data directory itself. Missing or empty split files use bundled defaults, so an empty directory tests the defaults. The validator uses a disposable copy for defaults, 2.x migration and backups. It leaves the original files untouched. To upgrade, back up your installation and let the plugin migrate it on startup.

| Exit code | Meaning |
| --- | --- |
| `0` | Offline checks passed. Verify the remaining checks on the target server. |
| `1` | Invalid configuration. Correct the reported setting or animation and run again. |
| `2` | Invocation or file access error. Check the directory, permissions and temporary storage. |

Use `schemaVersion: 1` for modern global settings in `config.yml`. An unmarked file is a 2.x migration source. Invalid versions and conflicting settings fail validation. Keep aliases in one populated file, either `placeholders.yml` or the older `placeholder.yml`.

Legacy files in `scripts/` cause a warning. The validator never opens or executes them. Fix unresolved calls at the reported locations. Review warnings for customised or unsupported 2.x command responses in `messages` and retired settings in `advanced.yml`, `hooks.yml` or `integrations.yml`. The two hook filenames still conflict if both contain settings.

Offline checks include loading, animation compilation, the 15-row Sidebar limit and the proxy setting (`integrations.bungeeCord` in `config.yml` or `usingBungeeCord` in `advanced.yml`). To check compatibility, supply evidence from the target server's `/tm diagnostics` or your host. For example, this command checks a server that can display the Player list and lacks an economy provider.

```sh
java -jar TitleManager.jar ./candidate --server-version=1.15.2 \
  --player-list=available --vault-economy=unavailable --json
```

- `--server-version` accepts a numeric Minecraft release such as `1.15.2` or `26.3`. It determines the RGB fallback warning. The same release can use different server adapters, so confirm capabilities separately.
- Set `--titles`, `--actionbar`, `--player-list`, `--sidebar`, `--vault-economy` and `--vault-groups` individually with `=available`, `=unavailable` or `=unknown`. Vault needs a registered economy provider for balances and a permission provider with group support for group names.
- Omitted evidence is unknown. A required feature known to be unavailable is an error. An unknown requirement stays on the runtime checklist. Warnings describe possible changes in appearance. Neither warnings nor outstanding checks change a successful exit code.

Use `--json` for one JSON object on standard output, including on failure. The integer `exitCode` matches the process status. The `assumptions` object records option names without the leading dashes and their string values, or is empty for invocation errors. For editors, the [`diagnostics` array](../minecraft/authoring/README.md#diagnostic-contract) supplies stable codes, severity, stage, context, locations and suggested corrections when available. The `errors`, `warnings` and `runtimeChecks` arrays contain the same diagnostic strings as readable output. Fix errors and rerun before relying on the checklist, since loading may have stopped early. Check live placeholder values, proxy responses and in-game appearance on the server. Review diagnostics for sensitive values before sharing them.

## Preview legacy text conversion

Back up your 3.x installation and work on a copy. Run `java -jar TitleManager.jar ./candidate --text-format=preview` to see the proposed YAML. Stop here to cancel. Review warnings by file and field, then use `--text-format=apply` to write the validated changes. Normal upgrades and validation leave formatting alone. See the [migration guide](../website/manual/configuration.mdx#convert-legacy-text) for shared animations and combined conversions.
