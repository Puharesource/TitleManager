# Standard Paper profile

Run Standard manually before opening a runtime PR, including a draft. Follow the [Quick prerequisites and one-time EULA setup](README.md) first. Run from the root of each clean checkout.

```sh
./gradlew loadTest -PloadTestProfile=standard
```

Standard fixes the population at 100 and starts with freshly generated defaults. Omit `loadTestPlayers` and `loadTestConfig`. A measured Quick run with 100 players exercises only shipped defaults. Use the same JFR setting for both revisions. Standard enables the [measurement agent](MEASUREMENTS.md) automatically.

## What counts as a completed workload

The profile uses one isolated Paper server throughout. The client JVM decodes packets received over each of 100 loopback connections. A phase completes only when all clients verify their HUD. Paper independently records the player count on each tick.

| Phase | Checks |
| --- | --- |
| `setup`, `idle` | TitleManager starts in normal mode. Paper runs for six seconds without clients after settling. |
| `join` | All 100 clients connect in a burst and pass the [Quick welcome checks](README.md#what-quick-verifies), including Title timing, the Actionbar tip following the Title and each player's own Sidebar. |
| `warmup`, `steady` | After two seconds of warmup, sample six seconds of shipped defaults. Verify each player's name, the online count and progress of both animated displays. |
| `reload-static`, `static` | Reload the [static fixture](fixtures/static) through the console. Verify the new Player list and all three Sidebar rows, then check they stay visible for six seconds. |
| `reload-animated`, `animated` | Reload the [animated fixture](fixtures/animated). Check the Player list and all 15 Sidebar rows, including player, world and online placeholders, for six seconds. |
| `broadcast` | All 100 clients see a global Title with 5, 20 and 5 ticks for fade-in, stay and fade-out. Check full opacity between 500 ms and one second and expiry after two seconds. |
| `world-change` | Move TM0001 through TM0050 onto the Nether roof. Verify both displays show the correct world and player for everyone. |
| `world-broadcast` | Only the 50 Nether clients get the targeted Actionbar. Check visibility between 500 ms and one second and expiry after 3.5 seconds. |
| `disconnect` | Close the entire group and confirm Paper returns to zero connected players. |

The steady checks sample decoded Client state about every 100 ms. Each animated field must change independently in successive two-second windows. The animated fixture checks formatted header, footer, heading and all 15 rows, including during broadcasts. Shipped defaults check the gradient header and shining heading independently in three-second windows because adjacent 25-tick holds on the heading have the same color for 2.5 seconds. Check both online counts and the labels, values and order of all three Sidebar rows. Sampling can detect a frozen field but cannot verify every individual frame. The [simulation](../hud-simulation) remains the place for exact timing and packet counts. Sidebar rows display in descending score order, with the first fixture line at score zero.

Read the [measurement notes](MEASUREMENTS.md) for what each metric covers, including full collections outside timed phases. Keep join, disconnect, reload, broadcast and world-change costs separate from steady results.

## Prepare PR evidence

Gradle prints the absolute path of a `run-*.json` report under `testing/load-test/build/`. Keep its matching tick CSV and Paper log. The report includes the Git revision and dirty flag, plugin hash, CPU, memory, Java and Paper bootstrap lines, server settings, hashes of shipped configuration and workload fixtures, per-phase metrics and verified player counts. A hash of the hostname helps detect accidental comparisons across machines.

Run the same command in the target and candidate worktrees on the same host, with matching power settings and no competing load tests. Both worktrees need the same workload and measurement code. Record background activity, run order and any deliberate configuration differences. Alternate revisions across repeated pairs to estimate variation. Generate a Markdown table with the two report paths in target-first order.

```sh
python3 testing/load-test/compare_standard.py /path/to/target.json /path/to/candidate.json
```

The command rejects incomplete reports, dirty checkouts and mismatched conditions. A change to shipped defaults requires a separate explanation and a matched-configuration comparison. Keep the original reports for the full metrics, including client costs and HUD packet volume. Put the table, check outcomes, uncertainties and any accepted regressions in the PR Evidence section. One pair cannot establish a regression.

### Comparing revisions across the filename change

The [configuration names](../../docs/adr/0026-version-configuration-independently-of-releases.md) changed in #800. That release generated `sidebar.yml`, `announcements.yml` and `integrations.yml`. Fresh installations now omit the retired `integrations.yml`. Both `fixtures/static` and `fixtures/animated` now contain `sidebar.yml`, and `standard.py` replaces that file at reload. Reports from opposite sides of this change have different configuration, fixture and workload hashes, even for byte-identical YAML.

For #816 keep the original reports and prepare a separate matched control. Use clean revisions with the same workload scripts and fixture names, the same generated filenames and identical file contents. Verify that every reload replaces the active Sidebar. Record the control revisions and their changes, and use the unchanged comparator for the matched pairs.

### Acceptance test

After accepting the EULA, run the opt-in acceptance test from the repository root.

```sh
python3 -m unittest discover -s testing/load-test -p test_standard.py -v
```
