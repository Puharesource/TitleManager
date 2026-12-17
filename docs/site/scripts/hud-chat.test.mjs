import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { join, posix } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { strFromU8, unzipSync } from "fflate";

const site = fileURLToPath(new URL("../", import.meta.url));
const skill = join(site, "../../skills/titlemanager-minecraft-config");
const read = (file) => readFileSync(file, "utf8").replaceAll("\r\n", "\n");
const assets = process.env.HUD_RELEASE_ASSETS || join(site, "static/hud-designer");
const artifact = (file) => read(join(assets, `titlemanager-hud-${file}`));

test("a chat with only the pasted prompt can deliver a full fresh installation", () => {
  const prompt = artifact("prompt.txt");
  assert.doesNotMatch(prompt, /https?:|\]\(|references\/|examples\//);
  assert.match(prompt, /plugins\/TitleManager\//);
  const design = join(skill, "examples/designs/ravnborg");
  for (const file of readdirSync(design, { recursive: true, withFileTypes: true })) {
    if (file.isDirectory()) continue;
    const path = join(file.parentPath, file.name);
    const relative = path.slice(design.length + 1).replaceAll("\\", "/");
    assert.ok(prompt.includes(`\`${relative}\`\n\`\`\`${file.name.endsWith(".yml") ? "yaml" : "text"}\n${read(path).trimEnd()}\n\`\`\``), relative);
  }
});

test("offline advice covers a missing economy, old clients and a reversible focused edit", () => {
  const prompt = artifact("prompt.txt");
  for (const fact of [
    "/tm version", "Server version", "Client version", "2.x", "migrate", "redact",
    "permission", "backup", "affected", "unrelated", "restore", "/tm reload", "/tm diagnostics",
    "Vault", "%{balance}", "%{online}", "15", "1.14.1 | no | yes | legacy",
    "firstJoin", "ticks", "mockup",
  ]) assert.ok(prompt.includes(fact), fact);
});

test("both offline formats explain the migration trigger and unsupported legacy features", () => {
  for (const file of ["prompt.txt", "reference.md"]) {
    const guide = artifact(file);
    for (const fact of ["config.yml", "zero-byte", "non-empty", "legacy-client-support", "scripts/"]) {
      assert.ok(guide.includes(fact), `${file} lacks ${fact}`);
    }
  }
});

test("the downloaded knowledge file includes instructions, technical details and linked examples", () => {
  const reference = artifact("reference.md");
  assert.match(reference, /[Aa]ttach/);
  assert.match(reference, /paste/i);
  assert.doesNotMatch(reference, /\]\((?!https?:|#)/);
});

test("offline and attached guides explain how to verify the candidate or report an unchecked draft", () => {
  for (const guide of [artifact("prompt.txt"), artifact("reference.md")]) {
    assert.match(guide, /java -jar TitleManager\.jar \.\/candidate --json/);
    assert.match(guide, /plugin\.yml/);
    assert.match(guide, /Main-Class.*dev\.tarkan\.titlemanager\.bukkit\.configuration\.ValidatorCliKt/);
    assert.match(guide, /Never execute uploads/);
    assert.match(guide, /CLI is missing or mismatched/);
    assert.match(guide, /rerun after every change/);
    assert.match(guide, /Never reload without explicit consent/);
    assert.match(guide, /runtimeChecks/);
    assert.match(guide, /Offline checks passed/);
    assert.match(guide, /Draft only/);
  }
});

test("both copy actions and the knowledge download identify the installed skill release", () => {
  const page = JSON.parse(read(join(site, ".generated/hud-chat.json")));
  const guide = read(join(skill, "references/configuration.md"));
  if (process.env.TITLEMANAGER_JVM_VERSION) assert.equal(page.version, process.env.TITLEMANAGER_JVM_VERSION);
  assert.ok(guide.startsWith(`# TitleManager ${page.version} configuration\n`));
  assert.equal(page.prompt, artifact("prompt.txt"));
  assert.equal(page.browse, artifact("browse.txt"));
  assert.equal(page.referenceUrl, "/hud-designer/titlemanager-hud-reference.md");
  const tag = process.env.TITLEMANAGER_RELEASE_TAG;
  const release = tag?.startsWith("snapshot-") ? `${page.version} (${tag})` : page.version;
  assert.equal(artifact("reference.md").split("\n")[0], `# TitleManager HUD Designer · TitleManager ${release}`);
  for (const text of [page.prompt, page.browse]) {
    assert.ok(text.split("\n")[0].includes(`TitleManager ${release}. `));
  }
  assert.ok(page.browse.length < 1000);
  assert.match(page.browse, /https:\/\/\S+\/titlemanager-hud-reference\.md/);
  assert.match(page.browse, /paste/i);
  assert.match(page.browse, /permission/i);
  assert.match(page.browse, /checks/i);
});

test("a release copy points to the exact published knowledge file, even for snapshots", {
  skip: !process.env.TITLEMANAGER_RELEASE_TAG,
}, () => {
  const tag = process.env.TITLEMANAGER_RELEASE_TAG;
  const url = "https://github.com/Puharesource/TitleManager/releases/download/" + tag + "/titlemanager-hud-reference.md";
  assert.ok(artifact("browse.txt").includes(url), url);
});

test("installed and offline guides take a proposal through the downloadable Viewer to a reviewed export", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")));
  const installed = strFromU8(zip["titlemanager-minecraft-config/SKILL.md"]);
  for (const guide of [installed, artifact("prompt.txt"), artifact("reference.md")]) {
    for (const step of [
      "Import ZIP", "Fresh", "Focused changes", "baseline ZIP", "Alice", "Bob", "10–120",
      "Replay", "Edit files", "Apply and replay", "Download ZIP",
    ]) assert.ok(guide.includes(step), step);
    assert.ok(/consent.*declined.*text mockup/i.test(guide));
    assert.ok(/validate.*export.*baseline/i.test(guide));
    assert.ok(/text mockup.*offline check.*simulated.*live/i.test(guide), "report evidence separately");
  }
});

test("the documented Player lists ship with the same aliases and formatting", () => {
  const page = read(join(site, "docs/placeholders.mdx"));
  const reference = artifact("reference.md");
  for (const directory of ["player-status", "account"]) {
    for (const file of ["placeholder.yml", "player-list.yml"]) {
      const example = read(join(skill, "examples", directory, file)).trimEnd();
      assert.ok(page.includes(example), directory + "/" + file);
      assert.ok(reference.includes(example), directory + "/" + file);
    }
  }
  assert.ok(artifact("prompt.txt").includes("%{builtin:health:1}"));
  assert.ok(artifact("prompt.txt").includes("%{health-percentage|round:1|percent}"));
});

test("the documented Sidebar matches the offline two-column example", () => {
  const example = read(join(skill, "examples/columns/scoreboard.yml")).trimEnd();
  assert.ok(read(join(site, "docs/scoreboard.mdx")).includes(example));
  assert.ok(artifact("reference.md").includes(example));
  for (const guide of [artifact("prompt.txt"), artifact("reference.md")]) {
    for (const field of ["value", "scoreStyle", "fallback"]) assert.ok(guide.includes("`" + field + "`"), field);
  }
});

test("HUD Designer previews Sidebar conversion per world before opting in", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")));
  const installed = strFromU8(zip["titlemanager-minecraft-config/SKILL.md"]);
  for (const guide of [installed, artifact("prompt.txt"), artifact("reference.md")]) {
    for (const step of ["--sidebar-rows=preview", "sidebarConversion", "world_nether", "--sidebar-rows=apply"]) {
      assert.ok(guide.includes(step), step);
    }
  }
});

test("the browsing prompt offers a local Viewer handoff and a fallback without consent", () => {
  const prompt = artifact("browse.txt");
  assert.match(prompt, /local Viewer/);
  assert.match(prompt, /text mockup/);
  assert.match(prompt, /export/);
});

test("the release ZIP contains exactly one skill and its complete offline references", () => {
  const page = JSON.parse(read(join(site, ".generated/hud-chat.json")));
  const name = "titlemanager-minecraft-config";
  assert.equal(page.skillUrl, `/hud-designer/${name}.zip`);
  const files = unzipSync(readFileSync(join(assets, posix.basename(page.skillUrl))));
  const entry = `${name}/SKILL.md`;
  const manifest = strFromU8(files[entry]);
  assert.match(manifest, /^---\nname: titlemanager-minecraft-config\ndescription: .+\n---\n/);
  assert.equal(manifest.match(/^# .+$/m)?.[0], artifact("reference.md").split("\n")[0]);
  const linked = new Set([
    entry, `${name}/references/configuration.md`,
    `${name}/examples/returning-title/welcome-title.yml`,
    `${name}/examples/ravenhold-vault/scoreboard.yml`,
  ]);
  for (const file of linked) {
    assert.ok(files[file]?.length, `Missing or empty ZIP entry: ${file}`);
    if (!file.endsWith(".md")) continue;
    for (const [, target] of strFromU8(files[file]).matchAll(/\]\((?!https?:|#)([^)]+)\)/g)) {
      const path = posix.join(posix.dirname(file), target);
      assert.ok(path.startsWith(name + "/"), path);
      linked.add(path);
    }
  }
  // Check the generated guide's file list against the defaults shipped in the plugin.
  const defaults = readdirSync(join(site, "../../modules/bukkit/defaults/src/main/resources/DefaultConfigs"))
    .filter(file => file.endsWith(".yml"));
  for (const design of ["cirrus", "clash", "classic", "grove", "orbit", "ravnborg"]) {
    assert.ok(!files[`${name}/examples/designs/${design}/welcome.yml`], `${design} must keep its split Welcome`);
    for (const file of defaults) {
      if (file === "welcome.yml") continue;
      const path = `examples/designs/${design}/${file}`;
      linked.add(`${name}/${path}`);
    }
  }
  assert.deepEqual(Object.keys(files).sort(), [...linked].sort());

  const reference = artifact("reference.md");
  for (const file of linked) {
    const path = posix.relative(name, file);
    const original = read(join(skill, path));
    const archived = strFromU8(files[file]).replaceAll("\r\n", "\n");
    // Only the archive heading gains a release label.
    const expected = file === entry ? original.replace(/^# .+$/m, reference.split("\n")[0]) : original;
    assert.ok(archived === expected, `Stale ZIP entry: ${path}`);

    // In the single-file guide, links to attachments become searchable paths.
    const body = original.replace(/^---\n[\s\S]*?\n---\n/, "").trim();
    const included = path.endsWith(".md")
      ? body.replace(/\[([^\]]+)\]\((?!https?:|#)([^)]+)\)/g,
          (_, label, target) => label + " (`" + posix.join(posix.dirname(path), target) + "`)")
      : ["`" + path + "`", "```" + (path.endsWith(".yml") ? "yaml" : "text"), original.trimEnd(), "```"].join("\n");
    assert.ok(reference.includes(included), `Missing or stale in titlemanager-hud-reference.md: ${path}`);
  }
});

test("documentation links in the released guide resolve in the built site", {
  skip: !process.env.HUD_RELEASE_ASSETS,
}, () => {
  const links = artifact("reference.md").matchAll(/\]\((https:\/\/titlemanager\.tarkan\.dev\/[^)]+)\)/g);
  for (const [, target] of links) {
    const { pathname, hash } = new URL(target);
    const page = pathname.endsWith("/") ? pathname + "index.html" : pathname + ".html";
    const html = read(join(site, "build", page));
    if (hash) assert.ok(html.includes(`id="${hash.slice(1)}"`), `Missing anchor: ${target}`);
  }
});

test("the Quest replay ships with its complete configuration, rotation and conversion advice", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")));
  const reference = artifact("reference.md");
  for (const file of readdirSync(join(skill, "examples/announcements"))) {
    const path = `examples/announcements/${file}`;
    const content = read(join(skill, path));
    assert.ok(reference.includes(path), path);
    assert.ok(reference.includes(content.trimEnd()), path);
    assert.equal(strFromU8(zip[`titlemanager-minecraft-config/${path}`]), content);
  }
  for (const guide of [reference, artifact("prompt.txt")]) {
    for (const hint of [
      "--announcements=preview", "interval: 60s", "10 TPS", "120 seconds",
      "selection: weighted", "avoidRepeats", "persistSelection", "/tm ann preview -schedule=tours exit",
    ]) {
      assert.ok(guide.includes(hint), hint);
    }
  }
});

test("offline Welcome guidance includes the three designs and replay instructions", () => {
  const zip = unzipSync(readFileSync(join(assets, "titlemanager-minecraft-config.zip")));
  const reference = artifact("reference.md");
  for (const design of ["single", "variants", "world"]) {
    for (const file of readdirSync(join(skill, "examples/welcome", design))) {
      const path = `examples/welcome/${design}/${file}`;
      const content = read(join(skill, path));
      assert.ok(reference.includes(path), path);
      assert.ok(reference.includes(content.trimEnd()), path);
      assert.equal(strFromU8(zip[`titlemanager-minecraft-config/${path}`]), content);
    }
  }
  for (const guide of [reference, artifact("prompt.txt")]) {
    for (const hint of ["selection: random", "sequential", "shuffle", "weighted", "avoidRepeats: false",
      "onJoin", "onEnter", "seed", "--welcome=preview", "20 ticks"]) {
      assert.ok(guide.includes(hint), hint);
    }
  }
});

test("the documented shadow pulse ships with both Sidebar columns and every animation frame", () => {
  const page = read(join(site, "docs/animations.mdx"));
  const reference = artifact("reference.md");
  for (const file of ["scoreboard.yml", "styles.yml", "animations/warning.txt", "animations/recipient.txt"]) {
    const example = read(join(skill, "examples/shadows", file)).trimEnd();
    assert.ok(page.includes(example), file);
    assert.ok(reference.includes(example), file);
  }
  const api = read(join(site, "docs/developers.mdx"));
  for (const call of ['HudText.shadow("#663300", 0.8)', "TextShadow.disabled()"]) {
    assert.ok(api.includes(call));
    assert.ok(reference.includes(call));
  }
});
