import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";

const site = fileURLToPath(new URL("../", import.meta.url));
const skill = join(site, "../../skills/titlemanager-minecraft-config");
const read = (file) => readFileSync(file, "utf8").replaceAll("\r\n", "\n");
const artifact = (file) => read(join(site, "static/hud-designer", `titlemanager-hud-${file}`));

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
  assert.ok(reference.includes(read(join(skill, "references/configuration.md")).trimEnd()));
  assert.ok(reference.includes(read(join(skill, "examples/returning-title/welcome-title.yml")).trimEnd()));
  assert.ok(reference.includes(read(join(skill, "examples/ravenhold-vault/scoreboard.yml")).trimEnd()));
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
  assert.ok(guide.startsWith(`# TitleManager ${page.version} configuration\n`));
  assert.equal(page.prompt, artifact("prompt.txt"));
  assert.equal(page.browse, artifact("browse.txt"));
  assert.equal(page.referenceUrl, "/hud-designer/titlemanager-hud-reference.md");
  for (const text of [page.prompt, page.browse, artifact("reference.md")]) {
    assert.ok(text.split("\n")[0].includes("TitleManager " + page.version));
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
  for (const guide of [read(join(skill, "SKILL.md")), artifact("prompt.txt"), artifact("reference.md")]) {
    for (const step of [
      "Import ZIP", "Fresh", "Focused changes", "baseline ZIP", "Alice", "Bob", "10–120",
      "Replay", "Edit files", "Apply and replay", "Download ZIP",
    ]) assert.ok(guide.includes(step), step);
    assert.ok(/consent.*declined.*text mockup/i.test(guide));
    assert.ok(/validate.*export.*baseline/i.test(guide));
    assert.ok(/simulated.*live/i.test(guide));
  }
});

test("the browsing prompt offers a local Viewer handoff and a fallback without consent", () => {
  const prompt = artifact("browse.txt");
  assert.match(prompt, /local Viewer/);
  assert.match(prompt, /text mockup/);
  assert.match(prompt, /export/);
});
