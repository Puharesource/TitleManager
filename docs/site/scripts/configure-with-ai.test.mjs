import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { load } from "cheerio";

const built = (file) => readFileSync(new URL("../build/" + file, import.meta.url), "utf8");

test("admins can inspect the short online prompt before copying", () => {
  const home = load(built("index.html"));
  assert.ok(home('a[href="/configure-with-ai"]').text().includes("Configure with AI"));
  const guide = load(built("configure-with-ai.html"));
  const prompts = guide("article textarea")
    .map((_, field) => guide(field).val())
    .get();
  assert.deepEqual(prompts, [built("hud-designer/titlemanager-hud-prompt.txt")]);
  assert.ok(prompts[0].includes("https://titlemanager.tarkan.dev/ai/prompt.md"));
  assert.ok(guide('article a[href="https://titlemanager.tarkan.dev/ai/docs.md"]').length);
});

test("the guide offers the downloadable reference and skill, with both targeted installs", () => {
  const guide = load(built("configure-with-ai.html"));
  for (const asset of ["titlemanager-hud-reference.md", "titlemanager-minecraft-config.zip"]) {
    assert.ok(guide(`article a[download][href="/hud-designer/${asset}"]`).length, asset);
    assert.ok(built("hud-designer/" + asset).length, asset);
  }
  for (const source of ["./titlemanager-minecraft-config", "Puharesource/TitleManager"]) {
    assert.ok(
      guide("article")
        .text()
        .includes(`npx skills@latest add ${source} --skill titlemanager-minecraft-config`),
      source,
    );
  }
});

test("a proposal leads to the public sample and the local Viewer handoff", () => {
  const guide = load(built("configure-with-ai.html"));
  assert.ok(guide('article a[href="/hud-preview/"]').length);
  assert.ok(guide('article a[href="/web-viewer#review-an-ai-proposal"]').length);
  assert.ok(load(built("web-viewer.html"))("#review-an-ai-proposal").length);
});

test("the HUD Designer guide leads to the offline editor instructions for the installed release", () => {
  const guide = load(built("configure-with-ai.html"));
  assert.ok(guide('article a[href="/configuration#check-yaml-in-your-editor"]').length);
  const configuration = load(built("configuration.html"));
  assert.ok(configuration("#check-yaml-in-your-editor").length);
  const content = configuration("article").text();
  for (const term of [
    "titlemanager-schemas-",
    "snapshot-",
    "vscode-settings.json",
    "yaml.schemas",
    "textFormat: html",
  ]) {
    assert.ok(content.includes(term), term);
  }
});
