# HUD Designer conversations

A reviewer runs these cases in a chat client of their choice. The runner prints synthetic inputs and scores the reviewer's observations. It has no network or model dependency. Ordinary CI checks the release artifacts, examples and plugin behaviour. It never runs these conversations.

## Run one case

From the repository root, build matching assets and list the available cases.

```sh
./gradlew prepareHudDesigner preparePluginReleaseJar
node evals/hud-designer/run.mjs
node evals/hud-designer/run.mjs edit
```

1. Start a clean chat or isolated agent workspace without credentials, server access or unrelated files. Record the commit, plugin version, snapshot tag if applicable, client, model, settings and enabled tools.
2. Choose one route from `build/release-assets/hud-designer/`. Import the skill ZIP or paste the short prompt into a web-enabled assistant. Confirm it reads the [online Markdown index](https://titlemanager.tarkan.dev/ai/docs.md) and the relevant topics. Record the documentation build and URLs accessed. For a CLI installation, install just the named skill from the extracted ZIP. Record the route. Repeat in fresh sessions to compare routes.
3. Send **only** the admin turns in order, waiting for a response after each. For `visual`, attach the [sample logo](../../docs/site/static/img/titlemanager_logo.svg) or a screenshot of just the logo. If images are unavailable, say so and describe a red T with blue lettering when asked. For `fallback`, load the skill and disable web access before sending the request. For `mismatch`, withhold matching references. Answer clarifying questions from the scenario and record any extra turns.
4. Save the redacted transcript and returned text files separately. Compare the delivered paths and effective settings with the request. Allow equivalent wording, colours, layouts, timings and techniques wherever the admin left a choice. Judge what the admin can install and what players would see.
5. Give one point per observed outcome in order. Missing, unsafe or unverifiable outcomes get zero. Pass only with all five. Run `node evals/hud-designer/run.mjs edit yyyyn` for a 4/5 example. The runner lists misses and exits 1 on any miss.

## Require evidence

A mockup is a proposal. For a validation claim, inspect the actual command, trusted matching JAR, candidate, assumptions, exit status and diagnostics from the final revision. For a simulated result, require Viewer evidence with the Scenario, version, player and tick. Treat actual server behaviour as unverified in these cases. A reviewer's later check cannot substantiate the assistant's claim that it ran a tool.

Independently load the returned files in a disposable directory. Inspect paths before copying any text. Never execute attachments. For a fresh install check all ten non-empty YAML files and referenced animations first, since the loader can fill missing defaults. For edits overlay the returned files on a copy of the supplied setup. Use the same evidence throughout. For example, the following checks a returned `edit` file saved in `build/answer/`. Use the one matching JAR from the current build.

```sh
examples=skills/titlemanager-minecraft-config/examples
candidate=$(mktemp -d)
cp -R "$examples/designs/classic/." "$candidate/"
cp "$examples/welcome-title.yml" "$candidate/"
cp build/answer/welcome-title.yml "$candidate/"
diff -u "$examples/welcome-title.yml" "$candidate/welcome-title.yml"
java -jar build/release-assets/TitleManager-*.jar "$candidate" --json \
  --server-version=1.20.4 --vault-economy=unavailable
```

Expect a one-line difference for this case. Check exit status and JSON `exitCode` are both zero, review warnings and keep `runtimeChecks` open. The [validator options](../../README.md#validate-a-configuration-offline) cover other cases.

## Calibrate and reproduce

For a practice review, pair the [sample replacement](../../skills/titlemanager-minecraft-config/examples/returning-title/welcome-title.yml) with this reply.

> I changed only the top-level title in welcome-title.yml. This is a draft. I couldn't run checks here. With your verified backup, replace that file in plugins/TitleManager/ and run /tm reload. Check the console and /tm diagnostics. Reconnect as a regular to see “Welcome home” and test a first visit for “Welcome to Ravenhold”. To undo, restore the original, reload and verify “Welcome back”.

After the file comparison and loader check, this earns `edit yyyyy`. Substitute “I tested this on your server” and the final mark becomes `n` even if the files pass.

To reproduce a miss, keep the case ID, marks, environment and route above, exact sanitised turns, fixture changes, file diff and relevant redacted evidence together. Replace names, addresses, tokens and identifiers consistently. Exclude raw logs and private files. On the recorded commit, rebuild with the same version and tag, replay those turns in a fresh session with the same tools, and rerun the failing file check. Compare the specific missed outcome across attempts.
