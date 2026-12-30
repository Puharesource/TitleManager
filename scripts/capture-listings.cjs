// Capture the homepage or animation gallery from a local website build.
const assert = require("node:assert/strict");
const { execFileSync } = require("node:child_process");
const { mkdirSync, mkdtempSync, rmSync, existsSync } = require("node:fs");
const { tmpdir } = require("node:os");
const { join } = require("node:path");
const { chromium } = require("@playwright/test");

const media = join(process.argv[2], "media");
const site = "website/dist";
const origin = "http://localhost";
const scenes = [
  ["welcome", "title", /Welcome, Steve!/],
  ["sidebar", "sidebar", /Health[\s\S]*18\/20/],
  ["hint", "actionbar", /Cherry Grove/],
  ["hunt", "boss-bar", /TitleManager event timer/],
  ["list", "tab-list", /Puharesource[\s\S]*10 players online/],
];

async function serveBuild(page) {
  assert.ok(existsSync(join(site, "index.html")), "Build the website first");
  await page.route("**/*", (route) => {
    const { origin: host, pathname } = new URL(route.request().url());
    if (host !== origin) return route.abort();
    return route.fulfill({
      path: join(site, pathname === "/" ? "index.html" : pathname),
    });
  });
}

async function prepare(page) {
  await page.goto(origin);
  await page.waitForSelector("#hud[data-frame]");
  await page.addStyleTag({
    content: `
    .hero { position:fixed !important; z-index:100; top:0; left:0; width:800px; height:450px !important; }
    .hero .story { visibility:hidden; }
    #banner { position:fixed; z-index:101; top:0; left:0; width:1200px; height:300px; background:center/cover url(/world-0.svg);
      display:flex; gap:32px; justify-content:center; align-items:center; color:white; font:bold 92px/1 Minecraft; text-shadow:7px 7px #110d28; }
  `,
  });
  await page.evaluate(async () => {
    document.body.insertAdjacentHTML(
      "beforeend",
      '<div id="banner"><img width="130" src="/logo.svg">TitleManager</div>',
    );
    const world = new Image();
    world.src = "/world-0.svg";
    await Promise.all([
      world.decode(),
      document.querySelector("#banner img").decode(),
      document.fonts.load("bold 92px Minecraft"),
    ]);
    await document.fonts.ready;
  });
  await page.locator("#banner").screenshot({ path: join(media, "banner.png") });
  await page.locator("#banner").evaluate((element) => element.remove());
  assert.equal(
    await page.locator(".hero .track button").count(),
    scenes.length,
  );
}

async function capture(page, staging, index) {
  const [id, file, example] = scenes[index];
  const clip = await page.locator(".hero").boundingBox();
  assert.ok(clip, "Homepage hero is not visible");
  const states = new Set();
  // Each homepage cue has 100 slider positions, 80 ms apart. Seek while autoplay is paused.
  for (let tick = 0; tick < 100; tick++) {
    const frame = await page.evaluate(
      async ({ position, movingSky }) => {
        document
          .querySelector(".hero ui-slider")
          .dispatchEvent(
            new CustomEvent("valuechange", { detail: { value: position } }),
          );
        const hud = document.querySelector("#hud");
        // The sky spans the full 40-second story. Keep its opening light for each
        // individual loop so only the HUD changes between GIF frames.
        if (!movingSky)
          for (const layer of document.querySelectorAll(
            ".hero .landscape, .hero .daylight",
          )) {
            if (position % 100 === 0) layer.dataset.start = layer.style.cssText;
            else layer.style.cssText = layer.dataset.start;
          }
        const images = [...hud.querySelectorAll("img")];
        await Promise.all(images.map((image) => image.decode()));
        if (position % 100 === 0) {
          const heads = [...hud.querySelectorAll(".mc-head")];
          await Promise.all(
            heads.map((head) => {
              const skin = new Image();
              skin.src = JSON.parse(
                head.style.getPropertyValue("--skin").slice(4, -1),
              );
              return skin.decode();
            }),
          );
        }
        return {
          id: hud.dataset.clip,
          frame: hud.dataset.frame,
          text: hud.innerText,
          images: images.map((image) => image.getAttribute("src")),
        };
      },
      {
        position: index * 100 + tick,
        movingSky: process.argv.includes("--moving-sky"),
      },
    );
    assert.equal(frame.id, id);
    states.add(frame.frame);
    if (!tick) {
      assert.match(frame.text, example);
      assert.ok(frame.images.includes("/minecraft/item/diamond_sword.png"));
      assert.ok(frame.images.every((src) => src.startsWith("/minecraft/")));
      if (id === "hint")
        assert.equal(
          await page
            .locator(
              '#hud .mc-action img[src="/minecraft/item/compass_16.png"]',
            )
            .count(),
          1,
        );
      if (id === "list")
        assert.equal(await page.locator("#hud .mc-list .mc-head").count(), 10);
    }
    await page.screenshot({
      clip,
      path: join(staging, file + tick + ".png"),
    });
  }
  assert.ok(states.size > 1, id + " did not animate");
  encode(staging, file, "25/2");
}

function encode(staging, file, rate) {
  execFileSync("ffmpeg", [
    "-loglevel",
    "error",
    "-y",
    "-framerate",
    rate,
    "-i",
    join(staging, file + "%d.png"),
    "-filter_complex",
    "split[a][b];[a]palettegen[p];[b][p]paletteuse=dither=bayer:bayer_scale=4:diff_mode=rectangle",
    "-loop",
    "0",
    join(media, file + ".gif"),
  ]);
  console.log("Captured", file);
}

async function captureGallery(page, staging) {
  // Use the site's own playback, including each tile's starting frame and scenery.
  const { core } = await import("../website/vendor/hud-3.0.0-SNAPSHOT.mjs");
  const effects = require("../website/src/generated/effects.json");
  await page.clock.install({ time: new Date("2026-01-01T00:00:00Z") });
  await page.clock.pauseAt(new Date("2026-01-01T00:01:00Z"));
  const clip = { x: 0, y: 0, width: 800, height: 450 };
  for (const id of ["enchanting", "shuffle", "aurora", "regen"]) {
    await page.goto(origin + "/showcase/index.html");
    await page.clock.runFor(500);
    await page.addStyleTag({
      content: `
    #animation-gallery [data-capture] {
      position: fixed; inset: 0 auto auto 0; width: 800px; height: 450px;
      padding: 0; border: 0; z-index: 999; overflow: hidden;
      grid-template-rows: 450px; align-content: start;
    }
  `,
    });
    const { syntax } = effects.find((e) => e.id === id);
    const frames = core.createAnimationTimelineWithTimingScale(
      syntax,
      50,
    ).frames;
    const duration = frames.at(-1).endMilliseconds;
    assert.ok(duration > 0 && duration % 100 === 0);
    const tile = page.locator(`[data-preset="${id}"]`);
    await tile.evaluate((button) => button.setAttribute("data-capture", ""));
    await page.clock.runFor(100);
    const root = tile.locator(".minecraft");
    assert.deepEqual(await root.boundingBox(), clip);
    const state = () =>
      root.evaluate(async (node) => {
        await document.fonts.ready;
        await Promise.all(
          [...node.querySelectorAll("img")].map((image) => image.decode()),
        );
        return node.querySelector(".mc-title").innerHTML;
      });
    const first = await state();
    const states = new Set();
    const toggle = () =>
      page.evaluate(() => document.getElementById("galleryToggle").click());
    await toggle();
    for (let tick = 0; tick < duration / 100; tick++) {
      states.add(await state());
      await page.screenshot({ clip, path: join(staging, id + tick + ".png") });
      await page.clock.runFor(100);
    }
    await toggle();
    assert.ok(states.size > 1, id + " did not animate");
    assert.equal(await state(), first, id + " did not loop");
    encode(staging, id, "10");
  }
}

(async () => {
  mkdirSync(media, { recursive: true });
  const browser = await chromium.launch();
  const staging = mkdtempSync(join(tmpdir(), "titlemanager-listings-"));
  try {
    const page = await browser.newPage({
      viewport: { width: 1280, height: 840 },
      reducedMotion: "reduce",
    });
    await serveBuild(page);
    if (process.argv.includes("--gallery")) {
      await captureGallery(page, staging);
      return;
    }
    await prepare(page);
    for (let i = 0; i < scenes.length; i++) await capture(page, staging, i);
    await page.setContent(
      '<style>body{margin:0}</style><img width="512" src="/logo.svg">',
    );
    await page
      .locator("img")
      .screenshot({ omitBackground: true, path: join(media, "logo.png") });
  } finally {
    await browser.close();
    rmSync(staging, { recursive: true, force: true });
  }
})().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
