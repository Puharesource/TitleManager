import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { load } from "cheerio";

const built = (file) => readFileSync(new URL("../build/" + file, import.meta.url), "utf8");

test("admins can find Configure with AI and inspect both release prompts before copying", () => {
  const home = load(built("index.html"));
  assert.ok(home('a[href="/configure-with-ai"]').text().includes("Configure with AI"));
  const guide = load(built("configure-with-ai.html"));
  const prompts = guide("article textarea").map((_, field) => guide(field).val()).get();
  for (const kind of ["prompt", "browse"]) {
    assert.ok(prompts.includes(built(`hud-designer/titlemanager-hud-${kind}.txt`)), kind);
  }
});

test("the guide offers the downloadable reference and skill, with both targeted installs", () => {
  const guide = load(built("configure-with-ai.html"));
  for (const asset of ["titlemanager-hud-reference.md", "titlemanager-minecraft-config.zip"]) {
    assert.ok(guide(`article a[download][href="/hud-designer/${asset}"]`).length, asset);
    assert.ok(built("hud-designer/" + asset).length, asset);
  }
  for (const source of ["./titlemanager-minecraft-config", "Puharesource/TitleManager"]) {
    assert.ok(guide("article").text().includes(`npx skills@latest add ${source} --skill titlemanager-minecraft-config`), source);
  }
});
