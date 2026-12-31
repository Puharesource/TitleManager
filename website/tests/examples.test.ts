import { readFile } from "node:fs/promises"
import { readFileSync } from "node:fs"
import ai from "../src/generated/ai.json"
import { createHash } from "node:crypto"
import { textures } from "../src/lib/minecraft-assets"
import manifest from "../public/minecraft/manifest.json"
import { test, expect } from "vite-plus/test"
import {
  examples,
  initial,
  playgroundDraft,
  render,
  setMotion,
  sidebarLayouts,
} from "../src/lib/examples"
import { designFiles } from "../src/lib/designs"
import { effects, playgroundEffects } from "../src/lib/effects"
import { features } from "../src/lib/features"
import { showcaseGallery } from "../src/lib/showcase-gallery"
import { showcaseAnimations } from "../src/lib/showcase-animations"
import { landscape, showcaseSkies } from "../scenery"
import { core, motions } from "../src/lib/engine"
import { strFromU8, unzipSync } from "fflate"
import { cues, designs } from "../src/lib/content"
import { parse, stringify } from "yaml"
import reference from "../src/generated/reference.json"
test("every Playground feature exports its built-in directly in one YAML file", () => {
  for (const { id } of features) {
    const draft = playgroundDraft(id)
    const result = render(draft)
    const yaml = stringify(result.config, { lineWidth: 0 })
    expect(parse(yaml)).toEqual(result.config)
    expect(yaml).toContain(result.lines)
    expect(result.tracks).toEqual({})
    expect(yaml).not.toMatch(/\$\{[\w-]+\}|\[0;|animations\//)
    setMotion(draft, "Still")
    const plain = render(draft)
    expect(stringify(plain.config)).not.toContain("${")
    expect(plain.items).toHaveLength(1)
  }
})
test("numeric controls reject values the engine would silently change", () => {
  for (const [motion, input] of [
    ["timer", "181"],
    ["timer", "0"],
    ["regen", "25"],
    ["counter", "4;2147483648"],
    ["odometer", "0;-1000000000"],
    ["progress", "9;2"],
  ]) {
    const d = playgroundDraft("welcome")
    setMotion(d, motion)
    d.input = input
    expect(() => render(d), motion).toThrow(/Use /)
  }
})
test("each Playground animation previews the exact expression a server receives", () => {
  for (const { id } of playgroundEffects) {
    const draft = playgroundDraft("welcome")
    setMotion(draft, id)
    const { config, items, tracks } = render(draft)
    const { title } = parse(stringify(config, { lineWidth: 0 }))
    expect(title, id).toMatch(/^\$\{[a-z]+:.*\}$/)
    expect(tracks).toEqual({})
    const preview = core.createAnimationTimelineWithTimingScale(title, 50)
    expect(preview.errors, id).toEqual([])
    expect(preview.frames.length, id).toBeGreaterThan(1)
    expect(
      preview.frames.map((f) => f.text),
      id,
    ).toEqual(items.map((f) => f.text))
  }
})
for (const example of examples)
  test(example.label, () => {
    const draft = initial(example.id)
    const { items, lines, config, tracks } = render(draft)
    for (const animation of [lines, ...Object.values(tracks).map((track) => track.lines)]) {
      expect(core.createAnimationTimelineWithTimingScale(animation, 50).errors).toEqual([])
    }
    expect(reference.some((f) => f.title === draft.file)).toBe(true)
    expect(parse(stringify(config))).toEqual(config)
    expect(
      core
        .renderLegacyText(items[0].text)
        .map((x) => x.text)
        .join(""),
    ).toEqual(draft.text)
    expect(Math.min(...items.map((item) => item.stayMilliseconds))).toBe(draft.ticks * 50)
    expect(lines.split("\n").length).toBe(items.length)
    expect(JSON.stringify(config).includes("${first-light}")).toBe(items.length > 1)
  })
for (const [i, name] of designs.entries())
  test(name, () => {
    const files = designFiles(i, "Steve's SMP")
    expect(files["advanced.yml"]).toContain("textFormat: legacy")
    for (const file of ["player-list.yml", "actionbar.yml", "sidebar.yml"]) {
      expect(parse(files[file]).updateInterval).toBe("100ms")
      expect(files[file]).not.toContain("updateIntervalMilliseconds")
    }
    const greeting = parse(files["welcome-title.yml"]).firstJoin
    expect(greeting.delay).toMatch(/s$/)
    expect(greeting.stay).toBe("100t")
    const world = core.createAnimationTimelineWithTimingScale(
      files["animations/world-name.txt"],
      50,
    )
    expect(world.frames.length).toBeGreaterThan(1)
    expect(
      core
        .renderLegacyText(world.frames[0].text)
        .map((run) => run.text)
        .join(""),
    ).toContain("Steve's SMP")
    expect(Object.values(files).join(" ")).not.toMatch(/Ravnborg|[æøå]/i)
    for (const [key, data] of Object.entries(files)) {
      if (key.endsWith(".yml")) expect(parse(data)).toBeTypeOf("object")
      if (key.endsWith(".txt")) expect(core.createAnimationTimeline(data).isSuccess).toBe(true)
    }
  })
function luminance(rgb: number) {
  const [red, green, blue] = [16, 8, 0].map((shift) => {
    const channel = ((rgb >> shift) & 255) / 255
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * red + 0.7152 * green + 0.0722 * blue
}

test("the server designs still use every original animation in their exported settings", () => {
  const entries = reference.find((table) => table.title === "Registered animations")!.rows
  const registered = entries.map(([syntax]) => syntax.slice(2, -1).split(":")[0])
  const used = new Set<string>()
  for (const [i, name] of designs.entries()) {
    const files = designFiles(i, name)
    const animate = showcaseAnimations(files)
    const seen = new Set<string>()
    function check(source: string) {
      for (const [token, id] of source.matchAll(/\$\{([\w-]+)(?::[^{}]+)?\}/g)) {
        if (seen.has(token)) continue
        seen.add(token)
        const file = files["animations/" + id + ".txt"]
        if (file) check(file)
        if (!registered.includes(id)) {
          expect(file, token).toBeDefined()
          continue
        }
        used.add(id)
        const samples = [0, 300, 1200, 2300, 3500].map((ms) => animate(token, ms))
        expect(samples.join(""), token).not.toMatch(/Unknown-Animation|Invalid-Data|\$\{/)
        expect(new Set(samples).size, token).toBeGreaterThan(1)
      }
    }
    for (const key of ["player-list", "sidebar", "actionbar", "welcome-title"]) {
      check(files[key + ".yml"])
    }
  }
  expect([...used].sort()).toEqual(
    registered.filter((id) => !effects.some((entry) => entry.id === id)).sort(),
  )
})

test("the gallery previews each registered animation with its design's settings", () => {
  const entries = reference.find((table) => table.title === "Registered animations")!.rows
  const registered = entries.map(([syntax]) => syntax.slice(2, -1).split(":")[0])
  expect([...showcaseGallery, ...effects].map(({ id }) => id).sort()).toEqual(
    registered.filter((id) => !id.endsWith("-left") && !id.endsWith("-right")).sort(),
  )
  for (const effect of effects) {
    const sample = core.createAnimationTimeline(effect.syntax)
    expect(sample.errors, effect.id).toEqual([])
    expect(new Set(sample.frames.map((frame) => frame.text)).size, effect.id).toBeGreaterThan(1)
    const draft = initial("welcome")
    setMotion(draft, effect.id)
    const result = render(draft)
    expect(result.lines, effect.id).toContain(effect.id + ":[")
    expect(result.items.length, effect.id).toBeGreaterThan(1)
  }
  for (const effect of showcaseGallery) {
    const { id, title, design } = effect
    expect(title).toContain("${" + id)
    const animate = showcaseAnimations(designFiles(designs.indexOf(design), design))
    const frames = [0, 300, 1200, 2300].map((ms) =>
      animate(title, ms + (effect.offset ?? effect.cue)),
    )
    expect(frames.join(""), id).not.toMatch(/Unknown-Animation|Invalid-Data|\$\{/)
    expect(new Set(frames).size, id).toBeGreaterThan(1)
  }
})

test("the market swaps emeralds for the advertised item on the same line", () => {
  const files = designFiles(designs.indexOf("Economy"), "Economy")
  const animate = showcaseAnimations(files)
  const { footer } = parse(files["player-list.yml"])
  const trade = footer.split("\n").at(-1)
  for (const [i, item] of ["golden_apple", "ender_pearl", "diamond"].entries()) {
    for (const ms of [0, 500, 1000, 1500, 2000, 2450]) {
      const payment = animate(trade, i * 5000 + ms)
      const delivery = animate(trade, i * 5000 + 2500 + ms)
      expect(payment.match(/<sprite:[^>]+>/g)).toEqual(["<sprite:item/emerald>"])
      expect(delivery.match(/<sprite:[^>]+>/g)).toEqual(["<sprite:item/" + item + ">"])
      const before = (frame: string) => frame.split("<sprite:")[0].match(/[»«]/g)?.length ?? 0
      expect(before(payment) + before(delivery)).toBe(8)
      if (ms === 0) expect(before(payment)).toBe(0)
      if (ms === 2450) expect(before(payment)).toBe(8)
    }
  }
})

test("the Classic motto erases a word before writing the next", () => {
  const animate = showcaseAnimations(designFiles(designs.indexOf("Classic"), "Classic"))
  expect([0, 3000, 5000, 6000, 8000, 12000].map((ms) => animate("${motto}", ms))).toEqual([
    "Mine",
    "Min",
    "M",
    "",
    "C",
    "Craft",
  ])
})

test("Showcase samples the existing file when its name matches a built-in effect", () => {
  const render = showcaseAnimations({
    "gradients.yml": "gradients: {}",
    "animations/Shine.txt": "[2]Start\n[2]Middle\n[3]End",
  })
  expect(render("${shine}", 50)).toBe("Start")
  expect(render("${shine:[0;1;0][&3;&b]Label}", 250)).toBe("End")
})

test("Showcase keeps joined letters together when a gradient skips two loops", () => {
  const render = showcaseAnimations({
    "gradients.yml":
      'gradients: {fade: {colors: ["#000000", "#ffffff"], colorSpace: OKLCH, precision: 100}}',
  })
  const frame = render("${cgradient:[0;50;0][fade]é👩🏽‍💻!}", 573)
  expect(core.renderLegacyText(frame).map((run) => [run.text, run.color])).toEqual([
    ["é", "#636363"],
    ["👩🏽‍💻", "#000000"],
    ["!", "#636363"],
  ])
})

test("Showcase uses separate dusk scenery and preserves the homepage landscapes", async () => {
  for (const i of designs.keys()) {
    const original = await readFile(`public/world-${i}.svg`, "utf8")
    expect(landscape(i) === original, designs[i]).toBe(true)
    expect(landscape(i, true) === original, designs[i]).toBe(false)
  }
})

test("every Showcase title frame keeps at least 3:1 contrast against the mid-sky color", () => {
  for (const [i, name] of designs.entries()) {
    const sky = luminance(core.parseColorRgb(showcaseSkies[i][1]))
    const files = designFiles(i, name)
    const { frames } = core.createAnimationTimelineWithTimingScale(
      files["animations/world-name.txt"],
      50,
    )
    const letters = frames.flatMap(({ text }) =>
      core.renderLegacyText(text).map((run) => luminance(core.parseColorRgb(run.color!))),
    )
    expect(letters.length).toBeGreaterThan(0)
    expect((Math.min(...letters) + 0.05) / (sky + 0.05), name).toBeGreaterThanOrEqual(3)
  }
})

test("Survival shine brightens the gradient once from left to right and rests between passes", () => {
  const { lines, tracks } = render({ ...initial("sidebar"), ...sidebarLayouts[0] })
  const { frames, errors } = core.createAnimationTimelineWithTimingScale(lines, 50)
  expect(errors).toEqual([])
  const colors = frames.map(({ text }) =>
    core
      .renderLegacyText(text)
      .flatMap((run) => Array.from(run.text, () => core.parseColorRgb(run.color!))),
  )
  expect(colors.at(-1)).toEqual(colors[0])
  let lastPeak = 0
  for (const [letter, base] of colors[0].entries()) {
    const brightness = colors.map((frame) => {
      const channels = [16, 8, 0].map(
        (shift) => ((frame[letter] >> shift) & 255) - ((base >> shift) & 255),
      )
      expect(Math.min(...channels)).toBeGreaterThanOrEqual(0)
      return channels.reduce((a, b) => a + b)
    })
    const peak = brightness.indexOf(Math.max(...brightness))
    // Keep the sweep visible even when the viewer cannot distinguish the gradient hues.
    const highlight = colors[peak][letter]
    expect((luminance(highlight) + 0.05) / (luminance(base) + 0.05)).toBeGreaterThanOrEqual(3)
    expect(peak).toBeGreaterThan(lastPeak)
    expect(brightness[peak - 1]).toBeGreaterThan(0)
    expect(brightness[peak + 1]).toBeGreaterThan(0)
    lastPeak = peak
  }
  const compass = tracks.compass.items
  expect(compass.map((frame) => frame.endMilliseconds)).toEqual(
    frames.map((frame) => frame.endMilliseconds),
  )
  expect(new Set(compass.map((frame) => frame.text)).size).toBe(3)
})

test("the homepage opens with a red Title and blue Manager and varies each scene", () => {
  const story = cues.map(({ id }) => initial(id, true))
  expect(new Set(story.map((draft) => draft.motion)).size).toBe(story.length)
  const { items } = render(story[0])
  const colors = core
    .renderLegacyText(items[0].text)
    .flatMap((run) => Array.from(run.text, () => core.parseColorRgb(run.color!)))
  expect(colors).toHaveLength("TitleManager".length)
  for (const [i, rgb] of colors.entries()) {
    const red = (rgb >> 16) & 255
    const blue = rgb & 255
    expect(i < "Title".length ? red - blue : blue - red).toBeGreaterThan(100)
  }
})

test("color presets and homepage titles remain visible in grayscale without a flash at the loop boundary", () => {
  const gallery = ["Aurora", "Flare", "Shine", "Decode", "Wave", "Pulse"].map((motion) => {
    const draft = initial("welcome")
    setMotion(draft, motion)
    return draft
  })
  for (const draft of [...gallery, ...cues.map(({ id }) => initial(id, true))]) {
    const { motion } = draft
    const { items } = render(draft)
    const frames = items.map(({ text }) =>
      core
        .renderLegacyText(text)
        .flatMap((run) => Array.from(run.text, () => luminance(core.parseColorRgb(run.color!)))),
    )
    for (const i of frames[0].keys()) {
      const levels = frames.map((frame) => frame[i])
      const range = (Math.max(...levels) + 0.05) / (Math.min(...levels) + 0.05)
      expect(range, motion).toBeGreaterThanOrEqual(3)
      const steps = levels.map((value, j) => Math.abs(value - levels.at(j - 1)!))
      expect(Math.max(...steps), motion).toBeLessThan(0.35)
    }
  }
})

test("all presets fit standard file limits for long formatted names", () => {
  for (const motion of motions) {
    const d = initial("welcome")
    setMotion(d, motion)
    const full = render({
      ...d,
      text: "W".repeat(48),
      bold: true,
      italic: true,
      underline: true,
      ticks: 100,
    })
    const short = render({ ...d, text: "Sky", ticks: 100 })
    expect(full.lines.length, motion).toBeLessThanOrEqual(10000)
    if (!["Type", "Decode"].includes(motion))
      expect(full.items.at(-1)?.endMilliseconds).toBe(short.items.at(-1)?.endMilliseconds)
  }
})

test("typing holds the full name and never splits a combining mark or emoji", () => {
  const name = "Ae\u0301🪐"
  const { items } = render({ ...initial("welcome"), motion: "Type", text: name })
  const words = items.map(({ text }) =>
    core
      .renderLegacyText(text)
      .map((run) => run.text)
      .join(""),
  )
  expect(words[0]).toBe(name)
  expect(words.at(-1)).toBe(name)
  expect(new Set(words)).toEqual(new Set(["A", "Ae\u0301", name]))
})

test("the public skill points to the online guide with complete loops and the Playground's RGB shine", async () => {
  const zip = unzipSync(await readFile("public/titlemanager-minecraft-config.zip"))
  const file = "titlemanager-minecraft-config/SKILL.md"
  expect(Object.keys(zip)).toEqual([file])
  const skill = strFromU8(zip[file])
  expect(skill).toContain("https://titlemanager.tarkan.dev/ai/docs.md")
  expect(skill).toContain("https://titlemanager.tarkan.dev/ai/animations.md")
  expect(ai.animations).toContain("quest-shine.txt")
  const read = (file: string) => readFileSync("public/" + file, "utf8")
  expect(read("examples/shine/animations/quest-shine.txt").trimEnd()).toBe(
    render({ ...initial("sidebar"), text: "Quests" }).lines,
  )
  for (const [dir, file, title, duration] of [
    ["shine", "sidebar", "Quests", 4500],
    ["ravenhold", "player-list", "Ravenhold", 3650],
    ["designs/orbit", "player-list", "> > Orbit < <", 2500],
  ] as const) {
    const config = parse(read("examples/" + dir + "/" + file + ".yml"))
    const key = (config.title ?? config.header).slice(2, -1)
    const lines = read("examples/" + dir + "/animations/" + key + ".txt")
    const { frames, errors } = core.createAnimationTimelineWithTimingScale(lines, 50)
    expect(errors).toEqual([])
    expect(frames.at(-1)?.endMilliseconds).toBe(duration)
    for (const frame of frames)
      expect(
        core
          .renderLegacyText(frame.text)
          .map((run) => run.text)
          .join(""),
      ).toBe(title)
  }
})

test("refuse broken gradients", () => {
  const d = initial("welcome")
  d.colors[0] = "abcxyz"
  expect(() => render(d)).toThrow()
})
test("preserve OKLCH animation timing and codepoints", () => {
  const d = initial("welcome")
  d.colors = ["#ffaa00", "oklch(0.7 0.1 140)"]
  d.text = "Sky 🪐"
  d.motion = "Type"
  d.ticks = 19
  const { items } = render(d)
  expect(items.at(-1)?.stayMilliseconds).toBe(950)
  expect(
    core
      .renderLegacyText(items.at(-1)!.text)
      .map((x) => x.text)
      .join(""),
  ).toBe(d.text)
})

test("the exported location animation holds each reading for a full wave and softens only the handoff", () => {
  for (const product of [false, true]) {
    const { items, tracks, config } = render(initial("hint", product))
    expect(stringify(config)).toContain("<sprite:item/compass_16>")
    expect(items.at(-1)?.endMilliseconds).toBe(4800)
    const readingsTrack = core.createAnimationTimelineWithTimingScale(tracks.location.lines, 50)
    expect(readingsTrack.errors).toEqual([])
    expect(readingsTrack.frames.at(-1)?.endMilliseconds).toBe(19200)
    const readings = ["%{biome}", "%{coordinates}", "Facing %{direction}", "%{dimension}"]
    for (const [phase, reading] of readings.entries()) {
      const segment = readingsTrack.frames.slice(phase * items.length, (phase + 1) * items.length)
      expect(segment[0].startMilliseconds).toBe(phase * 4800)
      const colors = segment.map(({ text }) => {
        const [run] = core.renderLegacyText(text)
        expect(run.text).toBe(reading)
        return luminance(core.parseColorRgb(run.color!))
      })
      expect(colors).toEqual([...colors].reverse())
      expect(colors[0]).toBeLessThan(colors[1])
      expect(colors.filter((value) => value === 1).length * 150).toBeGreaterThanOrEqual(3600)
    }
  }
})

test("auxiliary animation files cover the full preview", () => {
  for (const id of [
    "welcome",
    "hint",
    "hunt",
    "sidebar",
    "list",
    "return",
    "announce",
    "animate",
  ]) {
    const result = render(initial(id, true))
    const entries = Object.entries(result.tracks)
    expect(entries).toHaveLength(1)
    for (const [name, track] of entries) {
      expect(stringify(result.config)).toContain("${" + name + "}")
      expect(track.items.at(-1)?.endMilliseconds).toBe(result.playback.at(-1)?.endMilliseconds)
      expect(new Set(track.items.map((item) => item.text)).size).toBeGreaterThan(1)
    }
    const fixed = render({ ...initial(id), motion: "Still" })
    expect(Object.keys(fixed.tracks)).toHaveLength(0)
    expect(stringify(fixed.config)).not.toContain("${")
  }
})

test("every bundled texture matches the mc-api source manifest", async () => {
  expect(Object.keys(manifest.files).sort()).toEqual([...textures].sort())
  for (const [path, { url, sha256 }] of Object.entries(manifest.files)) {
    if (path === "entity/player/custom/puharesource.png") {
      expect(url).toBe("https://mc-api.bisai.dev/v1/skin/143b3b133d37419193f8cc9df4dee85f")
    } else {
      expect(url).toBe("https://mc-api.bisai.dev/v1/assets/textures/" + path)
    }
    const bytes = await readFile("public/minecraft/" + path)
    expect(createHash("sha256").update(bytes).digest("hex")).toBe(sha256)
  }
})

test("the full Playground ticker budget includes the last message", () => {
  const messages = ["A", "B", "C", "D"].map((x) => x.repeat(38))
  const draft = playgroundDraft("welcome")
  setMotion(draft, "ticker")
  draft.input = messages.join(";")
  const frames = render(draft).playback.map((item) =>
    core
      .renderLegacyText(item.text)
      .map((part) => part.text)
      .join(""),
  )
  for (const message of messages) expect(frames).toContain(message)
})
