const assert = require("node:assert/strict");
const { execFileSync } = require("node:child_process");
const { readFileSync } = require("node:fs");
const { chromium } = require("playwright");

const [, , url, staging] = process.argv;

// Read rendered positions in GUI pixels, independent of the browser and viewport sizes.
async function sidebarGeometry(page, scale, resolution) {
  await page.selectOption("#resolution", resolution);
  await page.selectOption("#scale", String(scale));
  return page.locator("#sidebar > div:not(:first-child)").evaluateAll(
    async (rows, width) => {
      await document.fonts.ready;
      const screen = document.querySelector("#viewport").getBoundingClientRect();
      const unit = screen.width / width;
      return rows.map((row) => {
        const [label, value] = row.children;
        const left = label.getBoundingClientRect();
        const right = value?.getBoundingClientRect();
        return {
          label: label.textContent,
          value: value?.textContent ?? "",
          left: (left.left - screen.left) / unit,
          gap: right && (right.left - left.right) / unit,
          inset: right && (screen.right - right.right) / unit,
          height: row.getBoundingClientRect().height / unit,
        };
      });
    },
    Number(resolution.split("×")[0]) / scale,
  );
}

function near(actual, expected) {
  assert.ok(Math.abs(actual - expected) < 0.1, `Expected ${expected} GUI pixels, got ${actual}`);
}

const hudSurfaces = [
  "#bossBars > div:first-child",
  "#title",
  "#subtitle",
  "#actionbar",
  "#playerList > div:first-child",
  "#playerList > div:last-child",
  "#sidebar > div:first-child",
  "#sidebar > div:last-child > span:first-child",
  "#sidebar .score",
];

// Put the independent Title fixtures in the Sidebar label and value on protocol 774.
async function verifyObjectReplay(page) {
  const component = (file) =>
    require("node:fs")
      .readFileSync(
        __dirname + "/../testing/hud-simulation/src/test/resources/formatting/" + file + ".hex",
        "utf8",
      )
      .trim()
      .slice(2);
  const objects = component("1.21.11-objects");
  const head = component("1.21.9-head");
  const fetches = [];
  page.on("request", (request) => {
    const path = new URL(request.url());
    if (
      path.origin !== new URL(url).origin ||
      (request.resourceType() === "image" &&
        !["/landscape.svg", "/titlemanager_logo.svg"].includes(path.pathname))
    )
      fetches.push(request.url());
  });
  const packet = (id, payload, tick = 0) => ({ tick, id, payload, recipient: "Alice" });
  const sample = {
    versions: ["1.21.11"],
    version: "1.21.11",
    adapters: [],
    tickDurations: {},
    tick: 0,
    endTick: 10,
    environment: [{ tick: 0, online: [{ name: "Alice" }], disconnectedAt: {}, worlds: {} }],
    packets: [
      packet(0x68, "036f626a00080001410000"),
      packet(0x60, "01036f626a"),
      packet(0x6c, "0161036f626a0201" + objects + "0102" + head),
    ],
    upcoming: [packet(0x6c, "0161036f626a0201" + head + "0102" + objects, 1)],
  };
  await page.route("**/scenario.js", (route) =>
    route.fulfill({
      contentType: "application/javascript",
      body: "const sampleReplays = " + JSON.stringify({ "1.20.4": sample }),
    }),
  );
  await page.goto(url);
  const images = page.locator("#sidebar [role=img]");
  for (const scale of [1, 2, 3]) {
    const [row] = await sidebarGeometry(page, scale, "1280×720");
    assert.equal(await images.count(), 6);
    near(row.inset, 1);
    near(row.gap, 8);
    near(row.height, 9);
    const boxes = await images.evaluateAll((nodes) =>
      nodes.map((node) => {
        const box = node.getBoundingClientRect();
        const line = node.closest("#sidebar > div").getBoundingClientRect();
        const previous = node.previousElementSibling?.getBoundingClientRect();
        return {
          width: box.width,
          height: box.height,
          gap: previous && box.left - previous.right,
          top: box.top - line.top,
          bottom: line.bottom - box.bottom,
        };
      }),
    );
    const unit = ((await page.locator("#viewport").boundingBox()).width * scale) / 1280;
    for (const box of boxes) {
      near(box.width / unit, 8);
      near(box.height / unit, 8);
      if (box.gap != null) near(box.gap / unit, 0);
      assert.ok(box.top >= -0.1 && box.bottom >= -0.1, JSON.stringify(box));
    }
  }
  const labels = await images.evaluateAll((nodes) =>
    nodes.map((node) => node.getAttribute("aria-label")),
  );
  assert.match(labels[0], /diamond.*minecraft:items/i);
  assert.match(labels[1], /stand-in.*hud:item\/ruby.*hud:art/i);
  assert.match(labels[2], /Alice.*outer layer off/);
  assert.match(labels[3], /12345678-1234-1234-1234-123456789abc.*outer layer on/);
  assert.match(labels[4], /wide\/steve/);
  assert.match(await page.textContent("#objectWarning"), /stand-in.*hud:item\/ruby/i);
  assert.match(
    await images.last().evaluate((node) => getComputedStyle(node).filter),
    /drop-shadow.*18, 103, 171/,
  );
  // Compare the rendered pixels through a frame change and a rewind, fully offline.
  await page.context().setOffline(true);
  const pixels = () => images.evaluateAll((nodes) => nodes.map((node) => node.toDataURL()));
  const initial = await pixels();
  assert.equal(new Set(initial).size, 5);
  assert.equal(initial[2], initial[5]);
  await page.click("#tick");
  assert.deepEqual(await pixels(), [initial[5], ...initial.slice(0, 5)]);
  near((await sidebarGeometry(page, 3, "1280×720"))[0].inset, 1);
  await page.press("#seek", "Home");
  assert.deepEqual(await pixels(), initial);
  assert.deepEqual(fetches, []);
}

// Replay the independent protocol 769 Title component on all the HUD surfaces.
// 1.21.3 shares these IDs and the NBT layout, but ignores the override.
async function verifyShadowReplay(page) {
  const title = require("node:fs")
    .readFileSync(
      __dirname + "/../testing/hud-simulation/src/test/resources/formatting/1.21.4-shadow.hex",
      "utf8",
    )
    .trim();
  const text = title.slice(2);
  const packet = (id, payload) => ({ tick: 0, id, payload, recipient: "Alice" });
  const versions = ["1.21.4", "1.21.3"];
  const sample = {
    versions,
    version: "1.21.4",
    adapters: [],
    tickDurations: {},
    tick: 12,
    endTick: 120,
    environment: [{ tick: 0, online: [{ name: "Alice" }], disconnectedAt: {}, worlds: {} }],
    packets: [
      packet(parseInt(title.slice(0, 2), 16), text),
      packet(0x6a, text),
      packet(0x51, text),
      packet(0x74, text + text),
      packet(0x0a, "01".repeat(16) + "00" + text + "3f000000030205"),
      packet(0x64, "036f626a00" + text + "0000"),
      packet(0x5c, "01036f626a"),
      packet(0x68, "0161036f626a0201" + text + "0102" + text),
    ],
    upcoming: [],
  };
  await page.route("**/scenario.js", (route) =>
    route.fulfill({
      contentType: "application/javascript",
      body:
        "const sampleReplays = " +
        JSON.stringify({
          "1.20.4": sample,
          "1.21.4": sample,
          "1.21.3": { ...sample, version: "1.21.3" },
        }),
    }),
  );
  await page.goto(url);
  await page.waitForSelector("#title span");
  await page.evaluate(() => document.fonts.ready);
  const heading = page.locator("#title");
  const rendered = await heading.screenshot();
  const withoutShadow = await heading.screenshot({
    style: "#title span:last-child { text-shadow: none !important }",
  });
  assert.ok(rendered.equals(withoutShadow), "C is already drawn without a shadow");
  await page.click("#toggleList");
  for (const version of versions) {
    await page.selectOption("#version", version);
    for (const selector of hudSurfaces) {
      const shadows = await page
        .locator(selector + " > span")
        .evaluateAll((nodes) => nodes.map((span) => getComputedStyle(span).textShadow));
      const normal = await page
        .locator(selector)
        .evaluate((node) => getComputedStyle(node).textShadow);
      assert.notEqual(normal, "none");
      assert.equal(shadows[0], normal, selector);
      if (version === "1.21.4") {
        assert.match(shadows[1], /^rgba\(18, 103, 171, 0\.584\) /, selector);
        assert.equal(shadows[2], "none", selector);
      } else assert.deepEqual(shadows, [normal, normal, normal], selector);
    }
  }
}

async function verifyShadowPackage(page, ready) {
  await page.selectOption("#recipient", "Bob");
  await page.selectOption("#version", "1.21.4");
  await ready();
  const styles = (selector) =>
    page.locator(selector + " > span").evaluateAll((nodes) =>
      nodes.map((span) => {
        const { color, textShadow, filter } = getComputedStyle(span);
        return { text: span.textContent, color, textShadow, filter };
      }),
    );
  const heading = await styles("#title");
  assert.deepEqual(
    heading.map((span) => span.text),
    ["L", "★", "R"],
  );
  assert.match(heading[0].textShadow, /^rgba\(51, 102, 153, 0\.5\) /);
  assert.equal(heading[1].textShadow, "none");
  assert.equal(heading[2].textShadow, heading[0].textShadow);
  assert.match(await page.textContent("#fontWarning"), /hud:icons/);
  const [red, gold, dashes] = await styles("#subtitle");
  assert.notEqual(red.color, gold.color);
  assert.match(red.textShadow, /^rgb\(0, 0, 0\) /);
  assert.equal(gold.textShadow, red.textShadow);
  assert.equal(dashes.textShadow, "none");
  assert.equal(dashes.filter, "none");
  await page.selectOption("#version", "1.21.3");
  await ready();
  assert.match(await page.textContent("#status"), /shadow/i);
  assert.equal(await page.textContent("#title"), "L★R");
  const normal = await page.locator("#title").evaluate((node) => getComputedStyle(node).textShadow);
  assert.ok((await styles("#title")).every((span) => span.textShadow === normal));
  const older = await styles("#subtitle");
  assert.deepEqual(
    older.map((span) => span.color),
    [red.color, gold.color, dashes.color],
  );
  assert.match(older[2].filter, /^drop-shadow/);
}

// Hand-authored 1.20.4 packets. The Viewer consumes them through the same Scenario
// entry point as the packaged sample, independently of the plugin's text encoder.
async function verifyStyledReplay(page) {
  const packet = (id, payload, tick = 0) => ({ tick, id, payload, recipient: "Alice" });
  // NBT text "Hi" in hud:heading, bold gold, then an RGB non-bold "A" and inherited "!".
  const greeting =
    "0a0800047465787400024869080004666f6e74000b6875643a68656164696e67" +
    "010004626f6c6401080005636f6c6f720004676f6c6409000565787472610a00000002" +
    "08000474657874000141010004626f6c6400080005636f6c6f7200072331324142333400" +
    "080004746578740001210000";
  const secret =
    "0a0800047465787400044869646501000a6f62667573636174656401" +
    "0100066974616c69630101000a756e6465726c696e65640101000d737472696b657468726f75676801" +
    "080004666f6e7400116d696e6563726166743a756e69666f726d00";
  const subtitle = greeting.replace("6875643a68656164696e67", "6875643a63617074696f6e");
  const sample = {
    versions: ["1.20.4"],
    version: "1.20.4",
    adapters: [],
    tickDurations: {},
    tick: 12,
    endTick: 120,
    environment: [
      { tick: 0, online: [{ name: "Alice" }, { name: "Bob" }], disconnectedAt: {}, worlds: {} },
    ],
    packets: [
      packet(0x63, greeting),
      packet(0x61, greeting),
      packet(0x4a, greeting),
      packet(0x6a, greeting + greeting),
      packet(0x0a, "01".repeat(16) + "00" + greeting + "3f000000030205"),
      packet(0x5c, "036f626a00" + greeting + "0000"),
      packet(0x55, "01036f626a"),
      packet(0x5f, "0161036f626a0201" + greeting + "0102" + greeting),
    ],
    upcoming: [
      packet(0x4a, secret, 13),
      packet(0x4a, "0800044e657874", 15),
      packet(0x61, subtitle, 16),
    ],
  };
  await page.route("**/scenario.js", (route) =>
    route.fulfill({
      contentType: "application/javascript",
      body: "const sampleReplays = " + JSON.stringify({ "1.20.4": sample }),
    }),
  );
  await page.goto(url);
  await page.click("#toggleList");
  for (const selector of hudSurfaces) {
    const styles = await page
      .locator(selector + " > span")
      .evaluateAll((nodes) =>
        nodes.map((span) => [
          span.textContent,
          getComputedStyle(span).color,
          getComputedStyle(span).fontWeight,
        ]),
      );
    assert.deepEqual(
      styles,
      [
        ["Hi", "rgb(255, 170, 0)", "700"],
        ["A", "rgb(18, 171, 52)", "400"],
        ["!", "rgb(255, 170, 0)", "700"],
      ],
      selector,
    );
  }
  // Both styled columns set the width. The client reserves six pixels for
  // ': ' and paints the value at the outer edge, two pixels beyond the label inset.
  for (const [scale, resolution] of [
    [1, "854×480"],
    [2, "1280×720"],
    [4, "1920×1080"],
  ]) {
    const [row] = await sidebarGeometry(page, scale, resolution);
    near(row.inset, 1);
    near(row.gap, 8);
    near(row.height, 9);
    const bar = await page.getByRole("progressbar").evaluate((node) => {
      const screen = document.querySelector("#viewport").getBoundingClientRect();
      const unit = parseFloat(getComputedStyle(node).fontSize) / 8;
      const rect = node.getBoundingClientRect();
      return {
        top: (rect.top - screen.top) / unit,
        width: rect.width / unit,
        height: rect.height / unit,
        center: (rect.left + rect.width / 2 - screen.left - screen.width / 2) / unit,
        fill: node.firstElementChild.getBoundingClientRect().width / unit,
        dividers: node.childElementCount - 1,
      };
    });
    near(bar.top, 12);
    near(bar.width, 182);
    near(bar.height, 5);
    near(bar.center, 0);
    near(bar.fill, 91);
    assert.equal(bar.dividers, 9);
  }
  const warning = page.locator("#fontWarning");
  assert.ok(await warning.isVisible(), "A preview warning appears below the HUD");
  const message = await warning.textContent();
  assert.equal(message.match(/hud:heading/g)?.length, 1);
  assert.match(message, /width/i);
  assert.match(message, /glyph/i);
  assert.match(message, /fallback/i);
  await page.selectOption("#recipient", "Bob");
  assert.equal(await warning.isVisible(), false);
  await page.selectOption("#recipient", "Alice");
  await page.click("#tick");
  const first = await page.textContent("#actionbar");
  assert.equal(first.length, 4);
  assert.notEqual(first, "Hide");
  const style = await page.locator("#actionbar span").evaluate((node) => {
    const { fontStyle, textDecorationLine } = getComputedStyle(node);
    return [fontStyle, textDecorationLine];
  });
  assert.deepEqual(style, ["italic", "underline line-through"]);
  assert.match(await warning.textContent(), /minecraft:uniform/);
  await page.click("#tick");
  assert.notEqual(await page.textContent("#actionbar"), first);
  await page.click("#tick");
  assert.equal(await page.textContent("#actionbar"), "Next");
  assert.doesNotMatch(await warning.textContent(), /minecraft:uniform/);
  await page.click("#tick");
  assert.match(await warning.textContent(), /hud:caption/);
  await page.press("#seek", "End");
  assert.doesNotMatch(await warning.textContent(), /hud:caption/);
  assert.equal(await page.textContent("#actionbar"), "");
  assert.equal(await page.textContent("#title"), "");
}

// Paper 1.20.4 wire format. Suppression removes a bar and restoration adds it
// at its current fill, after the remaining bars. Effects are combined per viewer.
async function verifyBossBars(page) {
  const packet = (tick, id, body) => ({
    tick,
    id: 0x0a,
    payload: id.repeat(16) + body,
    recipient: "Alice",
  });
  const event = "000800025850"; // Add, NBT string "XP"
  const sample = {
    versions: ["1.20.4"],
    version: "1.20.4",
    adapters: [],
    tickDurations: {},
    tick: 0,
    endTick: 6,
    environment: [
      { tick: 0, online: [{ name: "Alice" }, { name: "Bob" }], disconnectedAt: {}, worlds: {} },
    ],
    packets: [
      packet(0, "01", "0008000551756573743f800000010004"),
      packet(0, "02", event + "3f800000040103"),
    ],
    upcoming: [
      packet(1, "02", "023f400000"),
      packet(1, "02", "040204"),
      packet(1, "02", "03080002476f"),
      packet(2, "02", "01"),
      packet(2, "03", "0008000453746f703f800000020001"),
      packet(3, "03", "01"),
      packet(3, "02", event + "3e800000040103"),
      packet(4, "02", "0500"),
      packet(5, "01", "01"),
      packet(5, "02", "01"),
      ...["01", "02", "03", "04", "05"].map((id) => packet(6, id, event + "3f800000040103")),
    ],
  };
  await page.route("**/scenario.js", (route) =>
    route.fulfill({
      contentType: "application/javascript",
      body: "const sampleReplays = " + JSON.stringify({ "1.20.4": sample }),
    }),
  );
  await page.goto(url);
  const check = async (rows, effects) => {
    assert.deepEqual(
      await page
        .getByRole("progressbar")
        .evaluateAll((nodes) =>
          nodes.map((node) => [
            node.getAttribute("aria-label"),
            Number(node.getAttribute("aria-valuenow")),
          ]),
        ),
      rows,
    );
    assert.equal(
      await page
        .locator("#bossEffects")
        .allTextContents()
        .then((values) => values.join()),
      effects,
    );
  };
  const all = "Dark sky · Music · Fog";
  const quest = ["Quest", 100];
  await check([quest, ["XP", 100]], all);
  await page.click("#tick");
  await check([quest, ["Go", 75]], all);
  await page.selectOption("#recipient", "Bob");
  await check([], "");
  await page.selectOption("#recipient", "Alice");
  await page.click("#tick");
  await check([quest, ["Stop", 100]], "Dark sky · Fog");
  await page.click("#tick");
  await check([quest, ["XP", 25]], all);
  await page.click("#tick");
  await check([quest, ["XP", 25]], "Fog");
  await page.click("#tick");
  await check([], "");
  await page.click("#tick");
  // At 240 GUI pixels high, only four tracks fit in the top third.
  assert.equal(await page.getByRole("progressbar").count(), 4);
  await page.selectOption("#scale", "1");
  assert.equal(await page.getByRole("progressbar").count(), 5);
  await page.press("#seek", "Home");
  await check([quest, ["XP", 100]], all);
}

// Paper 499 writer samples from SidebarValueTest, plus a formatting-only
// fixed value to check that no width is reserved for invisible section codes.
async function verifySidebarReplay(page) {
  const packet = (tick, hex) => ({
    tick,
    id: parseInt(hex.slice(0, 2), 16),
    payload: hex.slice(2),
    recipient: "Alice",
  });
  const sample = {
    versions: ["1.20.4"],
    version: "1.20.4",
    adapters: [],
    tickDurations: {},
    tick: 0,
    endTick: 7,
    environment: [{ tick: 0, online: [{ name: "Alice" }], disconnectedAt: {}, worlds: {} }],
    packets: [
      packet(0, "5c036f626a0008000548656c6c6f0000"),
      packet(0, "5501036f626a"),
      packet(0, "5f0162036f626a010108000450696e6700"),
      packet(
        0,
        "5f0161036f626a020108000450696e6701020a080005636f6c6f720005677265656e08000474657874000432346d7300",
      ),
    ],
    upcoming: [
      packet(1, "5f0161036f626a020108000450696e67010208000436316d73"),
      packet(2, "5c036f626a0208000548656c6c6f000100"),
      packet(2, "5f0161036f626a020108000450696e670102080000"),
      packet(3, "5f0161036f626a020108000450696e670102080003c2a761"),
      packet(4, "5f0161036f626a020108000450696e670100"),
      packet(5, "5c036f626a0208000548656c6c6f0000"),
      packet(
        5,
        "5f0161036f626a020108000450696e6701010a010004626f6c6401080005636f6c6f720004676f6c6400",
      ),
      packet(6, "42016101036f626a"),
      packet(7, "5c036f626a01"),
    ],
  };
  await page.route("**/scenario.js", (route) =>
    route.fulfill({
      contentType: "application/javascript",
      body: "const sampleReplays = " + JSON.stringify({ "1.20.4": sample }),
    }),
  );
  await page.goto(url);
  async function check(values) {
    const rows = await sidebarGeometry(page, 3, "1280×720");
    assert.deepEqual(
      rows.map((row) => [row.label, row.value]),
      values.map((value) => ["Ping", value]),
    );
    for (const row of rows) {
      near(row.left, rows[0].left);
      if (row.value) near(row.inset, 1);
    }
    return rows[0]?.left;
  }
  const start = await check(["24ms", "1"]);
  await page.click("#tick");
  near(await check(["61ms", "1"]), start);
  await page.click("#tick");
  const cleared = await check(["", ""]);
  assert.ok(cleared > start);
  for (let i = 0; i < 2; i++) {
    await page.click("#tick");
    near(await check(["", ""]), cleared);
  }
  await page.click("#tick");
  await check(["2", "1"]);
  assert.deepEqual(
    await page
      .locator("#sidebar .score > span")
      .evaluateAll((nodes) =>
        nodes.map((node) => [getComputedStyle(node).color, getComputedStyle(node).fontWeight]),
      ),
    [
      ["rgb(255, 170, 0)", "700"],
      ["rgb(255, 85, 85)", "400"],
    ],
  );
  await page.click("#tick");
  assert.ok((await check(["1"])) < cleared);
  await page.click("#tick");
  assert.equal(await page.textContent("#sidebar"), "");
  await page.press("#seek", "Home");
  near(await check(["24ms", "1"]), start);
}

// Read the actual colours of authored text, independent of the editor's token and element structure.
async function editorColours(page, ...samples) {
  const source = await page.getByLabel("File contents").inputValue();
  return page.getByRole("dialog", { name: "Configuration" }).evaluate(
    (dialog, { source, samples }) => {
      const walker = document.createTreeWalker(dialog, NodeFilter.SHOW_TEXT);
      let visible = "";
      const colours = [];
      while (walker.nextNode()) {
        const node = walker.currentNode;
        if (!node.parentElement.checkVisibility()) continue;
        const colour = getComputedStyle(node.parentElement).color;
        visible += node.data;
        for (let i = 0; i < node.length; i++) colours.push(colour);
      }
      const start = visible.indexOf(source);
      if (start < 0) throw new Error("Highlighted text must reproduce the file exactly");
      return samples.map((sample) => {
        const offset = source.indexOf(sample);
        if (offset < 0) throw new Error("Missing example " + sample);
        return colours[start + offset];
      });
    },
    { source, samples },
  );
}

// Inspect the visible colour strips under the authored text, regardless of editor markup.
function swatches(page) {
  return page.getByRole("dialog", { name: "Configuration" }).evaluate((dialog) => {
    const strips = [];
    const walker = document.createTreeWalker(dialog, NodeFilter.SHOW_TEXT);
    while (walker.nextNode()) {
      const node = walker.currentNode;
      if (!node.parentElement.checkVisibility()) continue;
      const style = getComputedStyle(node.parentElement);
      if (parseFloat(style.borderBottomWidth) < 3) continue;
      const image = style.borderImageSource;
      strips.push([node.data, image === "none" ? style.borderBottomColor : image]);
    }
    return strips;
  });
}

async function verifyColourPreviews(page) {
  await page.click("#editPackage");
  const input = page.getByLabel("File contents");
  await page.selectOption("#filename", "animations/rank.txt");
  const codes = "&0 &1 &2 &3 &4 &5 &6 &7 §8 §9 §a §b §C §d §e §f".split(" ");
  const expected = [
    "0, 0, 0",
    "0, 0, 170",
    "0, 170, 0",
    "0, 170, 170",
    "170, 0, 0",
    "170, 0, 170",
    "255, 170, 0",
    "170, 170, 170",
    "85, 85, 85",
    "85, 85, 255",
    "85, 255, 85",
    "85, 255, 255",
    "255, 85, 85",
    "255, 85, 255",
    "255, 255, 85",
    "255, 255, 255",
  ];
  await input.fill("[3]" + codes.join(" ") + " &k&l&m&n&o&r &x&1&2&a&b&3&4RGB &x&f&f");
  assert.deepEqual(await swatches(page), [
    ...codes.map((code, index) => [code, "rgb(" + expected[index] + ")"]),
    ["&x&1&2&a&b&3&4", "rgb(18, 171, 52)"],
  ]);
  await input.fill(
    '[3]<gold>Team</gold> <sprite:"red":"hud:item/blue"> <#12Ab34><head:%{player}> ' +
      "<color:dark_aqua>VIP <head:green> <icon:red> <style:blue> <#123> <red",
  );
  assert.deepEqual(await swatches(page), [
    ["gold", "rgb(255, 170, 0)"],
    ["#12Ab34", "rgb(18, 171, 52)"],
    ["dark_aqua", "rgb(0, 170, 170)"],
  ]);
  await page.selectOption("#filename", "styles.yml");
  await input.fill(
    'styles:\n  heading: {color: aqua, bold: true}\n  logo:\n    color: "#FFD700" # red\n    font: gold',
  );
  assert.deepEqual(await swatches(page), [
    ["aqua", "rgb(85, 255, 255)"],
    ["#FFD700", "rgb(255, 215, 0)"],
  ]);
  await page.selectOption("#filename", "icons.yml");
  await input.fill(
    'icons:\n  red: {sprite: "hud:item/blue", atlas: "gold"}\n  face: {head: "aqua", fallback: "#FFFFFF"}',
  );
  assert.deepEqual(await swatches(page), []);
  await page.selectOption("#filename", "player-list.yml");
  await input.fill(
    "textFormat: minimessage\nheader: '&a<red>Team</red> <head:%{player}>' # <gold>",
  );
  assert.deepEqual(await swatches(page), [["red", "rgb(255, 85, 85)"]]);
  await page.selectOption("#filename", "animations/rank.txt");
  await input.fill(
    "[3]<gradient:gold:#123456:aqua>ABC</gradient> %{gradient:[#112233,bold,#ABCDEF]Text}",
  );
  assert.deepEqual(await swatches(page), [
    ["gradient", "linear-gradient(to right, rgb(255, 170, 0), rgb(18, 52, 86), rgb(85, 255, 255))"],
    ["gold", "rgb(255, 170, 0)"],
    ["#123456", "rgb(18, 52, 86)"],
    ["aqua", "rgb(85, 255, 255)"],
    ["gradient", "linear-gradient(to right, rgb(17, 34, 51), rgb(171, 205, 239))"],
    ["#112233", "rgb(17, 34, 51)"],
    ["#ABCDEF", "rgb(171, 205, 239)"],
  ]);
  await input.press("ControlOrMeta+a");
  await input.press("ArrowLeft");
  for (let i = 0; i < 5; i++) await input.press("ArrowRight");
  const readout = page.getByRole("status", { name: "Colour preview" });
  assert.match(await readout.innerText(), /#FFAA00 → #123456 → #55FFFF/);
  await input.fill("[3]<gradient:red:#FF>wrong %{gradient:[#fff,#000000]Text} <gradient:gold:");
  assert.deepEqual(await swatches(page), []);
  await page.selectOption("#filename", "gradients.yml");
  await input.fill(`gradients:
  dawn: {colorSpace: HSL, precision: 2, colors: ['#ff0000', '#00ff00']}
  night:
    colorSpace: 'HSL Long'
    precision: 2
    colors:
      - "#ff0000"
      - "#00ff00" # '#000000'`);
  const pair = [
    ["#ff0000", "rgb(255, 0, 0)"],
    ["#00ff00", "rgb(0, 255, 0)"],
  ];
  assert.deepEqual(await swatches(page), [...pair, ...pair]);
  await page.selectOption("#filename", "animations/rank.txt");
  await input.fill(
    "[3]${gradient:[DAWN]AB} ${cgradient:[night]AB} ${cycle:[3]dawn} ${cycle:missing}",
  );
  const short = "linear-gradient(to right, rgb(255, 0, 0), rgb(255, 255, 0), rgb(0, 255, 0))";
  const long = "linear-gradient(to right, rgb(255, 0, 0), rgb(0, 0, 255), rgb(0, 255, 0))";
  assert.deepEqual(await swatches(page), [
    ["DAWN", short],
    ["night", long],
    ["dawn", short],
  ]);
  await input.press("ArrowLeft");
  assert.match(await readout.innerText(), /Unresolved gradient.*missing/);
  const edit = page.getByRole("button", { name: "Edit colour" });
  assert.ok(await edit.isDisabled());
  await clickSource(page, "DAWN");
  assert.ok(await edit.isDisabled(), "A reference cannot edit its shared definition");
  await page.selectOption("#filename", "gradients.yml");
  await input.fill(
    "gradients:\n  fog: {colorSpace: OKLCH Long, precision: 2, colors: ['oklch(0% 0 0)', '#ffffff']}",
  );
  assert.deepEqual(await swatches(page), [
    ["oklch(0% 0 0)", "rgb(0, 0, 0)"],
    ["#ffffff", "rgb(255, 255, 255)"],
  ]);
  await page.selectOption("#filename", "animations/rank.txt");
  await input.fill("[3]${gradient:[fog]ABC}");
  assert.deepEqual(await swatches(page), [
    ["fog", "linear-gradient(to right, rgb(0, 0, 0), rgb(99, 99, 99), rgb(255, 255, 255))"],
  ]);
  await input.fill("[3]%{gradient:[oklch(0% 0 0), #ffffff, oklch long]ABC}");
  const [fog, ...stops] = await swatches(page);
  assert.match(fog[1], /rgb\(99, 99, 99\)/);
  assert.deepEqual(stops, [
    ["oklch(0% 0 0)", "rgb(0, 0, 0)"],
    ["#ffffff", "rgb(255, 255, 255)"],
  ]);
  await clickSource(page, "oklch(0% 0 0)");
  await edit.click();
  await page.getByLabel("Hex colour").fill("#FFFFFF");
  await page.getByRole("button", { name: "Apply colour" }).click();
  assert.match(
    await input.inputValue(),
    /^\[3\]%\{gradient:\[oklch\([^)]+\), #ffffff, oklch long\]ABC}$/,
  );
  await input.fill("[3]${gradient:[dawn]Incomplete");
  assert.deepEqual(await swatches(page), []);
  await input.fill("[3]%{gradient:[#112233,#abcdef]Incomplete");
  assert.deepEqual(await swatches(page), []);
  await clickSource(page, "#112233");
  assert.ok(await edit.isDisabled());
  await page.click("#editor .cancel");
}

// Click the visible source at the given text, through the editable overlay.
async function clickSource(page, sample) {
  const point = await page
    .getByRole("dialog", { name: "Configuration" })
    .evaluate((dialog, sample) => {
      const walker = document.createTreeWalker(dialog, NodeFilter.SHOW_TEXT);
      while (walker.nextNode()) {
        const node = walker.currentNode;
        const index = node.data.indexOf(sample);
        if (index < 0 || !node.parentElement.checkVisibility()) continue;
        const range = new Range();
        range.setStart(node, index);
        range.setEnd(node, index + sample.length);
        const rect = range.getBoundingClientRect();
        return [rect.x + rect.width / 2, rect.y + rect.height / 2];
      }
      throw new Error("Missing source text " + sample);
    }, sample);
  await page.mouse.click(...point);
}

async function verifyColourEditing(page) {
  await page.click("#play");
  await page.click("#editPackage");
  const before = await page.textContent("#position");
  const input = page.getByLabel("File contents");
  const edit = page.getByRole("button", { name: "Edit colour" });
  await page.selectOption("#filename", "animations/rank.txt");
  const frame = "[20]§CFirst &6Next";
  await input.fill(frame);
  await input.press("ControlOrMeta+a");
  await input.press("ArrowLeft");
  for (let i = 0; i < 5; i++) await input.press("ArrowRight");
  await input.press("Tab");
  assert.ok(
    (await edit.isVisible()) && (await edit.evaluate((button) => button.matches(":focus"))),
  );
  await page.keyboard.press("Enter");
  const palette = page.getByRole("combobox", { name: "Minecraft colour" });
  const apply = page.getByRole("button", { name: "Apply colour" });
  assert.equal(await palette.inputValue(), "red");
  assert.equal(await palette.getByRole("option").count(), 16);
  await page.keyboard.type("green");
  assert.equal(await palette.inputValue(), "green");
  await page.keyboard.press("Tab");
  await page.keyboard.press("Enter");
  assert.equal(await input.inputValue(), "[20]§AFirst &6Next");
  assert.deepEqual(await swatches(page), [
    ["§A", "rgb(85, 255, 85)"],
    ["&6", "rgb(255, 170, 0)"],
  ]);
  await page.keyboard.press("ControlOrMeta+z");
  assert.equal(await input.inputValue(), frame);
  await page.selectOption("#filename", "player-list.yml");
  await input.fill(
    "textFormat: minimessage\nheader: |-\n  <red>Outer\n  <red>Inner</red></red>\nfooter: <red>Other</red>",
  );
  await clickSource(page, "red");
  await edit.click();
  await palette.selectOption("yellow");
  await apply.click();
  assert.equal(
    await input.inputValue(),
    "textFormat: minimessage\nheader: |-\n  <yellow>Outer\n  <red>Inner</red></yellow>\nfooter: <red>Other</red>",
  );
  const config = String.raw`textFormat: mixed
header: "<sprite:\"minecraft:items\":\"minecraft:item/diamond\"> <head:%{player}>"
footer: '<gradient:gold:#123456:aqua>XYZ</gradient>' # keep #123456
worlds: {}
`;
  await input.fill(config);
  await clickSource(page, "#123456");
  assert.ok(await edit.isEnabled());
  await edit.click();
  const hex = page.getByLabel("Hex colour");
  assert.equal(await hex.inputValue(), "#123456");
  await hex.fill("#DEADBE");
  await page.keyboard.press("Escape");
  assert.equal(await input.inputValue(), config);
  await edit.click();
  await hex.fill("#FF");
  await apply.click();
  assert.equal(await input.inputValue(), config);
  await hex.fill("#DECAFF");
  await apply.click();
  assert.equal(await input.inputValue(), config.replace("#123456", "#DECAFF"));
  assert.deepEqual((await swatches(page)).slice(1), [
    ["gold", "rgb(255, 170, 0)"],
    ["#DECAFF", "rgb(222, 202, 255)"],
    ["aqua", "rgb(85, 255, 255)"],
  ]);
  await edit.click();
  await hex.fill("#abcdef");
  await apply.click();
  assert.equal(await input.inputValue(), config.replace("#123456", "#ABCDEF"));
  await edit.click();
  await hex.fill("#876543");
  await page.keyboard.press("Escape");
  await input.press("ControlOrMeta+z");
  assert.equal(await input.inputValue(), config.replace("#123456", "#DECAFF"));
  await input.press("ControlOrMeta+z");
  assert.equal(await input.inputValue(), config);
  await input.press("ControlOrMeta+Shift+z");
  assert.equal(await input.inputValue(), config.replace("#123456", "#DECAFF"));
  await page.selectOption("#filename", "styles.yml");
  const styles =
    'styles:\n  heading: {color: aqua, bold: true}\n  logo:\n    color: "#FFD700" # logo';
  await input.fill(styles);
  await clickSource(page, "aqua");
  assert.ok(await edit.isEnabled());
  await edit.click();
  await palette.selectOption("dark_green");
  await apply.click();
  assert.equal(await input.inputValue(), styles.replace("aqua", "dark_green"));
  await clickSource(page, "#FFD700");
  await edit.click();
  await page.getByLabel("Choose RGB colour").fill("#234567");
  await apply.click();
  assert.equal(
    await input.inputValue(),
    styles.replace("aqua", "dark_green").replace("#FFD700", "#234567"),
  );
  await page.selectOption("#filename", "animations/rank.txt");
  await input.fill("[20]&x&0&1&a&b&2&3Rank &6Next");
  await clickSource(page, "&x&0");
  assert.ok(await edit.isEnabled());
  await edit.click();
  await hex.fill("#DCBA12");
  await apply.click();
  assert.equal(await input.inputValue(), "[20]&x&d&c&b&a&1&2Rank &6Next");
  const tags =
    '[20]<gold><sprite:"minecraft:items":"minecraft:item/diamond"> <head:%{player}> ' +
    "<gold>%{name}</gold></gold> <gold>Next</gold>";
  await input.fill(tags);
  await clickSource(page, "gold");
  await edit.click();
  await palette.selectOption("blue");
  await apply.click();
  assert.equal(
    await input.inputValue(),
    '[20]<blue><sprite:"minecraft:items":"minecraft:item/diamond"> ' +
      "<head:%{player}> <gold>%{name}</gold></blue> <gold>Next</gold>",
  );
  await input.press("ControlOrMeta+z");
  assert.equal(await input.inputValue(), tags);
  // Flush Undo's queued select events before the click. Otherwise those events
  // can refresh the colour picker on behalf of the later caret change.
  await input.evaluate(
    () => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))),
  );
  assert.ok(await edit.isDisabled(), "Undo selects text spanning more than one colour tag");
  await clickSource(page, "gold");
  await edit.click();
  await palette.selectOption("yellow");
  await apply.click();
  assert.notEqual(
    await page.textContent("#position"),
    before,
    "Playback advances while choosing colours",
  );
  await page.click("#save");
  await page.waitForSelector("#editor:not([inert])", { state: "attached" });
  assert.equal(
    await page.isVisible("#editor"),
    false,
    await page.textContent("#editor [role=alert]"),
  );
  const downloaded = page.waitForEvent("download");
  await page.click("#downloadZip");
  const path = await (await downloaded).path();
  const exported = (name) => execFileSync("unzip", ["-p", path, name], { encoding: "utf8" });
  assert.equal(exported("player-list.yml"), config.replace("#123456", "#DECAFF"));
  assert.equal(
    exported("animations/rank.txt"),
    tags.replace("<gold>", "<yellow>").replace("</gold> <gold>", "</yellow> <gold>"),
  );
  if ((await page.getAttribute("#toggleList", "aria-pressed")) !== "true")
    await page.click("#toggleList");
  const middle = page.getByLabel("Player list", { exact: true }).getByText("Y", { exact: true });
  assert.equal(await middle.evaluate((node) => getComputedStyle(node).color), "rgb(222, 202, 255)");
}

async function verifyYamlEditor(page) {
  await page.context().grantPermissions(["clipboard-read", "clipboard-write"]);
  await page.click("#play");
  await page.click("#editPackage");
  const input = page.getByLabel("File contents");
  await page.selectOption("#filename", "welcome.yml");
  const [welcome, code, mini, player] = await editorColours(
    page,
    "Welcome",
    "&b",
    "gold",
    "player",
  );
  assert.equal(
    new Set([welcome, code, mini, player]).size,
    4,
    "The rich-text example uses legacy titles and a MiniMessage Actionbar",
  );
  for (const fields of [
    'duration: 5s, text: "<red>Hello</red>"',
    'text: "<red>Hello</red>", duration: 5s',
  ]) {
    await input.fill(`textFormat: legacy
actionbarTextFormat: minimessage
variants: {abc: {actionbar: {${fields}}, title: "<green>Next</green>"}}`);
    assert.deepEqual(await editorColours(page, "red", "green"), [mini, welcome]);
  }
  await input.fill(`textFormat: minimessage
actionbarTextFormat: 'legacy'
variants:
  red:
    actionbar:
      text: >-
        <bold>One</bold> &c \${rank}
    title: '<gold>Team</gold>'
  blue: {actionbar: {text: "<green>Two</green> &b"}, title: "<aqua>Group</aqua>"}`);
  const [block, inline, red, blue, title, other] = await editorColours(
    page,
    "bold",
    "green",
    "&c",
    "&b",
    "gold",
    "aqua",
  );
  assert.deepEqual(
    [block, inline, red, blue, title, other],
    [welcome, welcome, code, code, mini, mini],
  );
  await page.selectOption("#filename", "sidebar.yml");
  await input.fill("title: Stats");
  await page.selectOption("#filename", "animations/rank.txt");
  const [literal, legacy, tag] = await editorColours(page, "Rank", "&a", "bold");
  assert.deepEqual(
    [literal, legacy, tag],
    [welcome, code, welcome],
    "Animation inherits the Actionbar override",
  );
  await page.selectOption("#filename", "icons.yml");
  const [key, atlas, sprite, plain, variable] = await editorColours(
    page,
    "atlas",
    "minecraft:items",
    "minecraft:item/diamond",
    "Diamond",
    "player",
  );
  assert.equal(
    atlas,
    sprite,
    "Icon identifiers are distinct from keys, fallback text and placeholders",
  );
  assert.equal(new Set([key, atlas, plain, variable]).size, 4);

  const mining = (file) =>
    readFileSync("skills/titlemanager-minecraft-config/examples/mining/" + file, "utf8");
  await input.fill(mining("icons.yml"));
  assert.deepEqual(await editorColours(page, "head:", "player", "item/diamond", "Diamond"), [
    key,
    variable,
    atlas,
    plain,
  ]);
  await page.selectOption("#filename", "sidebar.yml");
  await input.fill(mining("sidebar.yml"));
  assert.deepEqual(
    await editorColours(
      page,
      "icon:",
      "portrait",
      "player",
      "head:",
      "false",
      "sprite:",
      "block/stone",
    ),
    [mini, atlas, variable, mini, atlas, mini, atlas],
  );

  await page.selectOption("#filename", "advanced.yml");
  await input.fill("textFormat: mixed");
  await page.selectOption("#filename", "player-list.yml");
  await input.fill(String.raw`header: "<style:heading>Team</style> <sprite:\"hud:icons\":\"hud:item/ruby\"> \\<red>
  # <head:%{player}:false> &d"
footer: '<sprite:''hud:items'':''hud:item/coin''> <icon:gem>' # <bold>`);
  const [style, arg, ruby, escaped, head, name, outer, amp, coin, icon, comment] =
    await editorColours(
      page,
      "style:",
      "heading",
      "hud:item/ruby",
      "red",
      "head:",
      "player",
      "false",
      "&d",
      "hud:item/coin",
      "icon:",
      "bold",
    );
  assert.deepEqual(
    [style, arg, ruby, escaped, head, name, outer, amp, coin, icon],
    [mini, atlas, atlas, plain, mini, variable, atlas, code, atlas, mini],
  );
  assert.ok(![plain, mini].includes(comment));

  await input.fill(
    "header: |-\n  <script>source</script> <style:heading>Team</style>\n  <head:%{player",
  );
  const [unknown, partial, expression] = await editorColours(page, "script", "head:", "player");
  assert.deepEqual([unknown, partial, expression], [plain, mini, variable]);
  const dialog = page.getByRole("dialog", { name: "Configuration" });
  assert.equal(
    (await dialog.ariaSnapshot()).split("Team").length - 1,
    1,
    "Only the editable source is announced",
  );
  await page.emulateMedia({ forcedColors: "active" });
  assert.ok(await input.isVisible());
  assert.notEqual(
    await input.evaluate((field) => getComputedStyle(field).color),
    "rgba(0, 0, 0, 0)",
  );
  await page.emulateMedia({ forcedColors: "none" });

  await input.fill(`{header: '<gold>Team</gold> &a', textFormat: legacy}`);
  assert.deepEqual(await editorColours(page, "gold", "&a"), [plain, code]);
  await input.fill(`{header: '<gold>Team</gold> &a', textFormat: minimessage}`);
  assert.deepEqual(await editorColours(page, "gold", "&a"), [mini, plain]);

  await input.fill(`textFormat: minimessage
header: '<gold>Team</gold> &a'
worlds:
  textFormat: {header: 'A world named textFormat'}`);
  assert.deepEqual(await editorColours(page, "gold", "&a"), [mini, plain]);
  const large =
    "header: |-\n" + "  <gold>Online</gold> <aqua>%{online|number}</aqua> &a\n".repeat(1100);
  await page.evaluate((value) => navigator.clipboard.writeText(value), large);
  await input.press("ControlOrMeta+a");
  await input.press("ControlOrMeta+v");
  const before = await page.textContent("#position");
  const start = Date.now();
  await input.pressSequentially("  <icon:gem> <head:%{player}>");
  assert.ok(Date.now() - start < 1000, "Typing a tag stays responsive near the 64 KiB file limit");
  assert.notEqual(await page.textContent("#position"), before, "The preview advances during edits");
  assert.equal(await input.inputValue(), large + "  <icon:gem> <head:%{player}>");
  await page.click("#editor .cancel");
  await page.click("#play");
}

async function verifyAnimationEditor(page) {
  await page.click("#editPackage");
  await page.selectOption("#filename", "animations/rank.txt");
  const colours = await editorColours(page, "20", "&a", "Rank", "bold");
  assert.equal(
    new Set(colours).size,
    4,
    "Timing, legacy colour, literal and MiniMessage in mixed mode",
  );
  const input = page.getByLabel("File contents");
  await input.fill("[3]🪐 Café ${shine:[0;2;0][&3;&b]Hi %{papi:hud_rank|trim|default:Guest}}");
  await input.press("End");
  await input.pressSequentially(" ${text_write:<gold>%{player");
  const nested = await editorColours(
    page,
    "[3]",
    "[0;",
    "shine",
    "text_write",
    "Hi",
    "papi",
    "player",
    "hud_rank",
    "trim",
    "Guest",
    "gold",
  );
  assert.equal(nested[0], nested[1], "Short frame and nested full timing");
  assert.equal(nested[2], nested[3], "Both animation names");
  assert.equal(nested[5], nested[6], "Incomplete placeholder remains highlighted");
  assert.equal(nested[7], nested[9], "Provider and transformation arguments");
  assert.equal(
    new Set(nested).size,
    7,
    "Timing, animation, literal, placeholder, argument, step and tag",
  );
  await input.fill("[3]%{gradient:[#ff0000,#00ff00]A|B|upper} %{player|lower}");
  const [payload, pipeText, step] = await editorColours(page, "A|B", "upper", "lower");
  assert.equal(pipeText, payload, "Pipes belong to the legacy gradient payload");
  assert.notEqual(step, payload);
  await page.selectOption("#filename", "animations/event.txt");
  const objects =
    '[0;20;0]&bRace <style:heading><sprite:"hud:icons":"hud:item/ruby"> ' +
    "<head:%{player}:false> <head:%{player}> <icon:currency></style> \\<red> <unknown>";
  await input.fill(objects);
  await input.press("End");
  await input.pressSequentially(' <sprite:items:"hud:item');
  const [
    literal,
    amp,
    tag,
    style,
    sprite,
    atlas,
    ruby,
    head,
    name,
    outer,
    icon,
    key,
    close,
    escaped,
    unknown,
    partial,
  ] = await editorColours(
    page,
    "Race",
    "&b",
    "style",
    "heading",
    "sprite",
    "hud:icons",
    "hud:item/ruby",
    "head:",
    "player",
    "false",
    "icon:",
    "currency",
    "/style",
    "red",
    "unknown",
    "items:",
  );
  assert.deepEqual(
    [amp, escaped, unknown],
    [literal, literal, literal],
    "MiniMessage feature overrides legacy",
  );
  assert.deepEqual([sprite, head, icon, close], [tag, tag, tag, tag]);
  assert.deepEqual([atlas, ruby, outer, key, partial], [style, style, style, style, style]);
  assert.equal(
    new Set([literal, tag, style, name]).size,
    4,
    "Arguments and nested placeholder inside tags",
  );

  await page.selectOption("#filename", "animations/status.txt");
  await input.fill(objects);
  const [plain, legacy, angle, variable] = await editorColours(
    page,
    "Race",
    "&b",
    "sprite",
    "player",
  );
  assert.equal(plain, angle, "Tags stay literal in a legacy feature");
  assert.equal(new Set([plain, legacy, variable]).size, 3);
  await page.selectOption("#filename", "player-list.yml");
  await input.fill(`textFormat: mixed
header: |-
  🪐 # <sprite:"hud:icons":"hud:item/ruby"> <head:%{player}>
  <icon:currency> &b\${shine:[0;2;0][&3;&b]Hi} %{name|default:Guest\\|Visitor}
footer: 'It''s \\<red> # <style:heading>Team</style>' # <bold> &c \${event}
worlds: {lobby: {header: "<head:%{name}:false>"}}`);
  const [
    yamlKey,
    text,
    blockTag,
    blockArg,
    person,
    named,
    code,
    effect,
    visitor,
    red,
    quoted,
    comment,
    ignored,
    flow,
  ] = await editorColours(
    page,
    "header",
    "🪐",
    "sprite",
    "hud:icons",
    "player",
    "icon:",
    "&b",
    "shine",
    "Visitor",
    "red",
    "style",
    "bold",
    "&c",
    "false",
  );
  assert.deepEqual([named, quoted], [blockTag, blockTag]);
  assert.deepEqual([visitor, flow], [blockArg, blockArg]);
  assert.equal(red, text);
  assert.equal(comment, ignored);
  assert.equal(new Set([yamlKey, text, blockTag, blockArg, person, code, effect, comment]).size, 8);
  // The feature references the file through another animation. Comments are never callers.
  await input.fill('textFormat: minimessage\nheader: "${rank}"');
  await page.selectOption("#filename", "sidebar.yml");
  await input.fill("title: Stats # ${status}");
  await page.selectOption("#filename", "animations/rank.txt");
  await input.fill("[3]${status}");
  await page.selectOption("#filename", "animations/status.txt");
  const [normal, ampersand, tagName] = await editorColours(page, "Race", "&b", "sprite");
  assert.equal(normal, ampersand);
  assert.notEqual(normal, tagName);
  await page.click("#editor .cancel");

  await page.context().grantPermissions(["clipboard-read", "clipboard-write"]);
  await page.click("#play");
  await page.click("#editPackage");
  await page.selectOption("#filename", "animations/status.txt");
  const before = await page.textContent("#position");
  const frames = "[0;8;0]&bCafé 🪐 %{player|upper} ${text_write:Hello}\n".repeat(1000);
  await page.evaluate((value) => navigator.clipboard.writeText(value), frames);
  await input.press("ControlOrMeta+a");
  await input.press("ControlOrMeta+v");
  await input.pressSequentially("[3]&aReady");
  assert.equal(await input.inputValue(), frames + "[3]&aReady");
  assert.notEqual(
    await page.textContent("#position"),
    before,
    "Playback advances while editing a large file",
  );
  const lastFrameVisible = await input.evaluate(async (field) => {
    await new Promise((resolve) => requestAnimationFrame(resolve));
    const viewport = field.getBoundingClientRect();
    const walker = document.createTreeWalker(field.closest("dialog"), NodeFilter.SHOW_TEXT);
    while (walker.nextNode()) {
      if (!walker.currentNode.data.includes("Ready")) continue;
      const range = new Range();
      range.selectNodeContents(walker.currentNode);
      const frame = range.getBoundingClientRect();
      if (frame.top >= viewport.top && frame.bottom <= viewport.bottom) return true;
    }
    return false;
  });
  assert.ok(lastFrameVisible, "The highlighted frame follows the caret past the first screen");

  // Keep an incomplete expression in a real running animation across undo, copy and export.
  const draft = "[0;10;0]&aReady 🪐\n[0;10;0]&bSet ${text_write:";
  await page.evaluate((value) => navigator.clipboard.writeText(value), draft);
  await input.press("ControlOrMeta+a");
  await input.press("ControlOrMeta+v");
  await input.pressSequentially("}");
  await input.press("ControlOrMeta+z");
  assert.equal(await input.inputValue(), draft);
  await input.press("Shift+ArrowLeft");
  await input.press("ControlOrMeta+c");
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), ":");
  await input.press("ControlOrMeta+a");
  await input.press("ControlOrMeta+c");
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), draft);

  await page.selectOption("#filename", "player-list.yml");
  const yaml = `textFormat: mixed
header: |-
  <gold>Online</gold> <aqua>%{online|number}</aqua>
  <style:heading>Team</style>
footer: '&eWelcome %{player} <gradient:gold:#123456:aqua>XYZ</gradient>' # Keep this comment
worlds: {}
`;
  await page.evaluate((value) => navigator.clipboard.writeText(value), yaml);
  await input.press("ControlOrMeta+a");
  await input.press("ControlOrMeta+v");
  await input.pressSequentially("<");
  await input.press("ControlOrMeta+z");
  assert.equal(await input.inputValue(), yaml);
  await input.press("ArrowUp");
  await input.press("Shift+ArrowRight");
  await input.press("ControlOrMeta+c");
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), "w");
  await input.press("ControlOrMeta+a");
  await input.press("ControlOrMeta+c");
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), yaml);
  const strips = await swatches(page);
  const stops = strips.slice(-3).map(([, color]) => color);
  assert.deepEqual(stops, ["rgb(255, 170, 0)", "rgb(18, 52, 86)", "rgb(85, 255, 255)"]);
  await page.click("#save");
  await page.waitForSelector("#editor:not([inert])", { state: "attached" });
  assert.match(await page.textContent("#editor [role=alert]"), /expression\.malformed/);
  const draftDownload = page.waitForEvent("download");
  await page.getByRole("button", { name: "Download draft" }).click();
  const draftPath = await (await draftDownload).path();
  const read = (file, entry) =>
    execFileSync("unzip", ["-p", file, entry], { encoding: "utf8" });
  assert.equal(read(draftPath, "animations/status.txt"), draft);
  assert.equal(read(draftPath, "player-list.yml"), yaml);

  await page.selectOption("#filename", "animations/status.txt");
  assert.equal(await input.inputValue(), draft);
  const complete = draft + "Go}";
  await input.fill(complete);
  await page.click("#save");
  await page.waitForSelector("#editor:not([inert])", { state: "attached" });
  assert.equal(
    await page.isVisible("#editor"),
    false,
    await page.textContent("#editor [role=alert]"),
  );
  const downloaded = page.waitForEvent("download");
  await page.click("#downloadZip");
  const path = await (await downloaded).path();
  assert.equal(read(path, "animations/status.txt"), complete);
  assert.equal(read(path, "player-list.yml"), yaml);
  if ((await page.getAttribute("#toggleList", "aria-pressed")) !== "true")
    await page.click("#toggleList");
  assert.match(await page.textContent("#playerList"), /Online 2\s*Team/);
  const rendered = await page.locator("#playerList").evaluate((list) => {
    const walker = document.createTreeWalker(list, NodeFilter.SHOW_TEXT);
    const colors = [];
    while (walker.nextNode()) {
      const node = walker.currentNode;
      if (/^[XYZ]$/.test(node.data)) colors.push(getComputedStyle(node.parentElement).color);
    }
    return colors;
  });
  assert.deepEqual(rendered, stops, "The same stops appear in order on the simulated Player list");
}

async function verifyDispatch(page) {
  const diagnostics = await page.textContent("#packageInfo");
  assert.match(diagnostics, /extension\.unavailable/);
  assert.match(diagnostics, /dispatch:map/);
  assert.doesNotMatch(diagnostics, /animation\.missing/);
  await page.context().grantPermissions(["clipboard-read", "clipboard-write"]);
  await page.click("#editPackage");
  await page.selectOption("#filename", "sidebar.yml");
  const source = page.locator("#text");
  const original = await source.inputValue();
  const broken = original.replace("title: Dispatch", "title: [");
  await source.fill(broken);
  await page.click("#save");
  await page.waitForSelector("#editor:not([inert])", { state: "attached" });
  assert.match(await page.textContent("#editor [role=alert]"), /sidebar.yml/);
  await source.press("ControlOrMeta+a");
  await source.press("ControlOrMeta+c");
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), broken);
  const draft = page.waitForEvent("download");
  await page.getByRole("button", { name: "Download draft" }).click();
  const path = await (await draft).path();
  const readBoard = (file) =>
    execFileSync("unzip", ["-p", file, "sidebar.yml"], { encoding: "utf8" });
  assert.equal(readBoard(path), broken);
  await page.click("#editor .cancel");
  const installation = page.waitForEvent("download");
  await page.click("#downloadZip");
  assert.equal(readBoard(await (await installation).path()), original);

  await page.click("#importZip");
  await page.setInputFiles("#archive", path);
  await page.check("#consent");
  await page.click("#importForm .primary");
  await page.waitForSelector("#editor[open]");
  await page.selectOption("#filename", "sidebar.yml");
  assert.equal(await source.inputValue(), broken);
  const repaired = original.replace("title: Dispatch", "title: Couriers");
  await source.fill(repaired);
  await page.click("#save");
  await page.waitForSelector("#editor:not([inert])", { state: "attached" });
  assert.match(await page.textContent("#sidebar"), /Couriers/);
  const corrected = page.waitForEvent("download");
  await page.click("#downloadZip");
  assert.equal(readBoard(await (await corrected).path()), repaired);
}

async function verify(page) {
  page.setDefaultTimeout(60000);
  await page.goto(url);
  const ready = () => page.waitForSelector("main:not([inert]) #version");
  async function importDesign(name, seconds) {
    await page.click("#importZip");
    await page.setInputFiles("#archive", staging + "/" + name + ".zip");
    await page.fill("#seconds", String(seconds));
    await page.check("#consent");
    await page.click("#importForm .primary");
    await page.waitForSelector("#importForm:not([inert])", { state: "attached" });
    assert.equal(
      await page.isVisible("#importDialog"),
      false,
      await page.textContent("#importForm [role=alert]"),
    );
  }

  await ready();
  assert.ok(await page.isVisible("#sampleInfo"));
  assert.equal(await page.isVisible("#welcome"), false);
  await importDesign("dispatch", 10);
  await verifyDispatch(page);
  await importDesign("rich-text", 30);
  await verifyColourPreviews(page);
  await verifyYamlEditor(page);
  await verifyAnimationEditor(page);
  await verifyColourEditing(page);
  await importDesign("welcome", 10);
  assert.ok(await page.isVisible("#welcome"));
  await page.click("#welcome");
  await page.fill("#welcomeSeed", "9223372036854775807");
  await page.fill("#welcomeVariant", "community");
  await page.click("#welcomeForm .primary");
  await ready();
  assert.equal(await page.textContent("#actionbar"), "Invite");
  await page.selectOption("#version", "1.8.8");
  await ready();
  assert.equal(await page.textContent("#actionbar"), "Invite");
  await page.click("#welcome");
  assert.equal(await page.inputValue("#welcomeSeed"), "9223372036854775807");
  await page.fill("#welcomeVariant", "");
  await page.click("#welcomeForm .primary");
  await ready();
  assert.equal(await page.textContent("#actionbar"), "Start");
  await importDesign("boss-bars", 10);
  await page.selectOption("#version", "1.20.4");
  await ready();
  const race = page.getByRole("progressbar", { name: "Race" });
  assert.equal(await race.getAttribute("aria-valuenow"), "75");
  assert.equal(await page.textContent("#bossEffects"), "Fog");
  await page.click("#environment");
  assert.equal(await page.locator("#pluginBossBar").count(), 1);
  await page.check("#pluginBossBar");
  await page.click("#conditions .primary");
  await ready();
  const quest = page.getByRole("progressbar", { name: "Quest" });
  assert.equal(await quest.getAttribute("aria-valuenow"), "50");
  await page.press("#seek", "End");
  assert.equal(await race.count(), 0);
  assert.ok(await quest.isVisible());
  assert.equal(await page.isVisible("#bossEffects"), false);
  await page.selectOption("#version", "1.8.8");
  await ready();
  assert.equal(await page.getByRole("progressbar").count(), 0);
  await page.selectOption("#version", "1.9");
  await ready();
  assert.ok(await quest.isVisible());
  await importDesign("classic", 30);
  await page.press("#seek", "End");
  assert.match(await page.textContent("#position"), /^Tick 600 /);
  await importDesign("ravnborg", 10);
  assert.match(await page.textContent("#position"), /^Tick 22 /);
  assert.match(await page.textContent("#sidebar"), /Ravnborg/);
  await page.click("#environment");
  assert.ok(await page.isEnabled("#ping"));
  await page.fill("#world", "Keep");
  await page.fill("#worldTime", "18000");
  await page.fill("#ping", "42");
  await page.fill("#permissions", "hud.vip");
  assert.equal(await page.locator("#maxHealth").count(), 1);
  await page.fill("#maxHealth", "32");
  await page.fill("#health", "24.5");
  await page.click("#experience summary");
  await page.fill("#level", "30");
  await page.fill("#xpProgress", "0.25");
  await page.fill("#totalXp", "9182");
  await page.click("#survival summary");
  await page.fill("#food", "15");
  await page.fill("#air", "-3");
  await page.click("#movement summary");
  await page.selectOption("#gamemode", "creative");
  await page.check("#flying");
  await page.fill("#locale", "da_dk");
  await page.click("#location summary");
  await page.fill("#x", "-0.2");
  await page.fill("#biome", "dark_forest");
  await page.selectOption("#dimension", "nether");
  await page.click("#conditions .primary");
  await ready();
  assert.equal(
    await page.isVisible("#environmentDialog"),
    false,
    await page.textContent("#status"),
  );
  await page.click("#integrations");
  assert.ok(await page.isEnabled("#hudRank"));
  await page.fill("#hudRank", "senior_builder");
  await page.fill("#balance", "1234.565");
  await page.click("#responses .primary");
  await ready();
  assert.equal(
    await page.isVisible("#integrationDialog"),
    false,
    await page.textContent("#status"),
  );
  await page.selectOption("#version", "1.8.8");
  await ready();
  assert.equal(await page.inputValue("#version"), "1.8.8", await page.textContent("#status"));
  await page.click("#integrations");
  assert.equal(await page.inputValue("#hudRank"), "senior_builder");
  assert.equal(await page.inputValue("#balance"), "1234.565");
  await page.click("#responses .cancel");
  await page.click("#environment");
  assert.equal(await page.inputValue("#world"), "Keep");
  assert.equal(await page.inputValue("#worldTime"), "18000");
  assert.equal(await page.inputValue("#ping"), "42");
  assert.equal(await page.inputValue("#permissions"), "hud.vip");
  for (const [field, expected] of Object.entries({
    health: "24.5",
    maxHealth: "32",
    level: "30",
    xpProgress: "0.25",
    totalXp: "9182",
    food: "15",
    air: "-3",
    gamemode: "creative",
    locale: "da_dk",
    x: "-0.2",
    biome: "dark_forest",
    dimension: "nether",
  }))
    assert.equal(await page.inputValue("#" + field), expected, field);
  assert.ok(await page.isChecked("#flying"));
  await page.click("#conditions .cancel");
  await page.press("#seek", "End");
  assert.match(await page.textContent("#sidebar"), /Ravnborg/);
  await page.press("#seek", "Home");
  await page.click("#environment");
  assert.equal(await page.inputValue("#world"), "world");
  assert.equal(await page.inputValue("#health"), "20");
  assert.equal(await page.isChecked("#flying"), false);
  await page.click("#conditions .cancel");
  const download = page.waitForEvent("download");
  await page.click("#downloadZip");
  const zip = await (await download).path();
  assert.match(
    execFileSync("unzip", ["-p", zip, "sidebar.yml"], { encoding: "utf8" }),
    /Ravnborg/,
  );

  await importDesign("sidebar", 10);
  await page.selectOption("#version", "1.20.4");
  await ready();
  const rows = await sidebarGeometry(page, 2, "1280×720");
  assert.deepEqual(
    rows.map((row) => [row.label, row.value]),
    [
      ["Player", "Alice"],
      ["", ""],
      ["Ping", "1234"],
      ["", "play.example.com"],
    ],
  );
  near(rows[1].height, 9);
  near(rows[3].gap, 8);
  for (const index of [0, 2, 3]) near(rows[index].inset, 1);
  // The wider value-only row controls the width across both animation frames.
  await page.locator("#seek").evaluate((slider) => {
    slider.value = "2500"; // Tick 50, midway through the next animation frame.
    slider.dispatchEvent(new Event("input"));
  });
  const changed = await sidebarGeometry(page, 2, "1280×720");
  assert.equal(changed[2].label, "Ping");
  assert.equal(changed[2].value, "9");
  near(changed[2].left, rows[2].left);
  near(changed[2].inset, 1);
  await page.selectOption("#version", "1.20.2");
  await ready();
  const legacy = await sidebarGeometry(page, 1, "854×480");
  assert.deepEqual(
    legacy.map((row) => [row.label, row.value]),
    [
      ["Player Alice", "3"],
      ["", "2"],
      ["Latency=0", "1"],
      ["play.example.com", "0"],
    ],
  );
  for (const row of legacy) near(row.inset, 1);
  assert.match(await page.textContent("#status"), /inline/);

  await importDesign("shadows", 10);
  await verifyShadowPackage(page, ready);

  await importDesign("objects", 10);
  await page.selectOption("#recipient", "Alice");
  for (const version of ["1.21.9", "1.21.11"]) {
    await page.selectOption("#version", version);
    await ready();
    const rows = await sidebarGeometry(page, 3, "1280×720");
    const images = page.locator("#sidebar [role=img]");
    assert.equal(await images.count(), 5);
    assert.deepEqual(
      rows.map((row) => row.label),
      ["LR", ""],
    );
    for (const row of rows) near(row.inset, 1);
    assert.doesNotMatch(await page.textContent("#objectWarning"), /stand-in/);
    const advance = await images.first().evaluate((icon) => {
      const box = icon.getBoundingClientRect();
      return ((icon.nextElementSibling.getBoundingClientRect().left - box.left) * 8) / box.width;
    });
    near(advance, 9);
    assert.equal(await images.nth(1).evaluate((icon) => getComputedStyle(icon).filter), "none");
    const pixels = await images.evaluateAll((nodes) => nodes.map((node) => node.toDataURL()));
    assert.equal(
      new Set(pixels).size,
      5,
      "Distinct items and different outer layers on the same head",
    );
  }
  await page.selectOption("#version", "1.21.5");
  await ready();
  assert.equal(await page.isVisible("#objectWarning"), false);
  assert.equal(await page.locator("#sidebar [role=img]").count(), 0);
  const fallbacks = await sidebarGeometry(page, 2, "1280×720");
  assert.deepEqual(
    fallbacks.map((row) => [row.label, row.value]),
    [
      ["LDiamondR", "Alice"],
      ["StoneEmerald", "Alice"],
    ],
  );
}

(async () => {
  const browser = await chromium.launch();
  try {
    await verifyObjectReplay(await browser.newPage());
    await verifyShadowReplay(await browser.newPage());
    await verifyStyledReplay(await browser.newPage());
    await verifyBossBars(await browser.newPage());
    await verifySidebarReplay(await browser.newPage());
    if (staging) await verify(await browser.newPage());
  } finally {
    await browser.close();
  }
})();
