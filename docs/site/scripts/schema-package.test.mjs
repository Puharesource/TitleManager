import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { basename } from "node:path";
import { test } from "node:test";
import { strFromU8, unzipSync } from "fflate";
import { getLanguageService, TextDocument } from "yaml-language-server";

const archive = process.argv[2];
const directory = basename(archive, ".zip");
const files = unzipSync(readFileSync(archive));
const workspace = "file:///server/";
const read = (name) => {
  assert.ok(files[name], `Missing ${name} in ${archive}`);
  return strFromU8(files[name]);
};

test("the editor settings pin every split file to a self-contained schema from this release", () => {
  const associations = JSON.parse(read(directory + "/vscode-settings.json"))["yaml.schemas"];
  const schemas = Object.keys(files).filter((name) => name.endsWith(".schema.json"));
  assert.deepEqual(Object.keys(associations).sort(), schemas.map((name) => "./" + name).sort());
  for (const name of schemas) {
    const file = basename(name, ".schema.json") + ".yml";
    assert.equal(associations["./" + name], "**/plugins/TitleManager/" + file);
    JSON.parse(read(name), (key, value) => {
      assert.notEqual(key, "$ref", `${name} must work as a standalone file`);
      return value;
    });
  }
});

test("the downloaded Welcome offers completion, help and diagnostics offline alongside a newer release", async () => {
  const example = directory + "/example/plugins/TitleManager/welcome-title.yml";
  const text = read(example);
  const shipped = new URL(
    "../../../skills/titlemanager-minecraft-config/examples/welcome-title.yml",
    import.meta.url,
  );
  assert.equal(text, readFileSync(shipped, "utf8"));

  // The newer release no longer offers the same fields. Only local ZIP entries are available.
  const installed = new Map(
    Object.entries(files).map(([name, data]) => [workspace + name, strFromU8(data)]),
  );
  installed.set(
    workspace + "titlemanager-schemas-v99.0.0/welcome-title.schema.json",
    '{"type":"array"}',
  );
  const service = getLanguageService({
    schemaRequestService: async (uri) => {
      assert.ok(installed.has(uri), "Unexpected schema " + uri);
      return installed.get(uri);
    },
  });
  const settings = JSON.parse(read(directory + "/vscode-settings.json"));
  service.configure({
    validate: true,
    hover: true,
    completion: true,
    schemas: Object.entries(settings["yaml.schemas"]).map(([path, pattern]) => ({
      uri: new URL(path, workspace).href,
      fileMatch: [pattern],
    })),
  });

  const open = (source, version) =>
    TextDocument.create(workspace + example, "yaml", version, source);
  const document = open(text, 1);
  assert.deepEqual(await service.doValidation(document, false), []);
  const hover = await service.doHover(document, document.positionAt(text.lastIndexOf("stay:")));
  assert.match(JSON.stringify(hover?.contents), /ticks/);
  const options = await service.doComplete(document, document.positionAt(text.length), false);
  assert.ok(options.items.some((item) => item.label === "textFormat"));
  const invalid = open(text + "textFormat: html\n", 2);
  const errors = await service.doValidation(invalid, false);
  assert.ok(
    errors.some((issue) => issue.range.start.line === document.positionAt(text.length).line),
  );
});
