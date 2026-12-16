# Inspect TitleManager packets locally

Use the repository's JDK 25 and Node.js setup. From the repository root, run

```sh
./gradlew runViewer
```

The task starts a server on an available loopback port and opens your browser.
Use the printed URL if the browser does not open or pass `-PopenViewer=false`
to skip automatic launch. Keep the task running. Press Ctrl+C to stop it.
The viewer runs offline after Gradle has downloaded the toolchains and
dependencies. It needs no game installation, game assets or live server.

## Try a title

1. Alice joins automatically and receives `Hello`. Use `-Ptitle=World` to
   change the initial message. Choose **+ Join** and enter `Bob`.
2. Run `/tm title msg Bob Welcome<nl>Back`. Switch the player above the
   HUD to check that Alice still sees her own title. Change **GUI scale**
   to check alignment and clipping.
3. Select a packet row to see its decoded fields and hex bytes. The first
   byte is the packet ID on these targets. Framing and compression are
   omitted. The browser feeds each recipient's bytes to a separate instance
   of the same Kotlin client used by the JVM tests.
4. Switch Minecraft versions. The viewer repeats the joins and commands
   with the selected server's automatic adapter. For example, the title
   packet changes from `0x63` on 1.20.4 to `0x45` on 1.8.8.

Each command advances two server ticks so the plugin can send timing and
text separately. The HUD shows a static, full-brightness preview of the
retained plain title and subtitle. The packet stream includes the timing
fields. Playback and styled components are outside this preview. The
backdrop is a local illustration. The bundled fonts may differ from
particular game releases.

## Edit configuration and animations

The default directory is `apps/hud-simulation/build/viewer-config`. Gradle
clean removes it. To keep edits, use a dedicated directory outside the
build tree. Relative paths resolve from the repository root.

```sh
./gradlew --offline runViewer -PviewerConfig=local/titlemanager
```

The viewer adds missing plugin defaults on startup. Its initial
`advanced.yml` sets `usingConfig: false` to keep automatic join messages
out of the stream. **Configuration** opens the YAML and animation editor.
**Save and reload** tries the change before writing the file. Alternatively,
edit the files on disk and click **Reload**. Try adding
`animations/greeting.txt` with `[0;20;0]Welcome`, reloading and running
`/tm title msg Alice ${greeting}`.

The viewer copies root `*.yml` and `animations/*.txt` into a disposable
plugin directory. A successful reload reruns all commands with the new
files. A failed reload keeps the last working inputs for later commands.
Invalid external edits stay on disk for correction. If startup fails with
the supplied files, the viewer reports the error and tries defaults.

## Verify the simulation

```sh
./gradlew --offline :apps:hud-simulation:test :modules:hud-client:jvmTest :modules:hud-client:jsNodeTest
```

Read the [Kotlin scenario guide](SCENARIOS.md), [target matrix](MATRIX.md)
and [reference packets](REFERENCES.md) for virtual time, adapter overrides
and independent checks. The simulated server and viewer are separate from
the shipped plugin and documentation playground.
