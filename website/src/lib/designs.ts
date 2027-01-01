import { frames } from "./engine"
import raw from "../generated/designs.json"
import shipped from "../generated/shipped.json"
import { shippedName } from "./shipped"
import directional from "../generated/directional.json"
import { designs, shippedIndex } from "./content"
import { parse, stringify } from "yaml"

const themes = [
  { motion: "Flare", colors: ["#2cc6af", "#79cd83", "#33c4ba"], ticks: 2 },
  { motion: "Aurora", colors: ["#ffa537", "#ffce54", "#fffce7", "#ffb544"], ticks: 2 },
  { motion: "Decode", colors: ["#40beff", "#30d8e6", "#40beff"], ticks: 2 },
  { motion: "Pulse", colors: ["#ff90a0", "#fff8e6"], ticks: 3 },
  { motion: "Wave", colors: ["#a7ed33", "#fffbd5", "#ffe556", "#ffae34"], ticks: 2 },
  { motion: "Classic", colors: [], ticks: 12 },
]
const emerald = "<sprite:item/emerald>"
const diamond = "<sprite:item/diamond>"
const xp = "<sprite:item/experience_bottle>"
const compass = "<sprite:item/compass_16>"
const sword = "<sprite:item/diamond_sword>"
const pick = "<sprite:item/diamond_pickaxe>"
const pearl = "<sprite:item/ender_pearl>"
const apple = "<sprite:item/golden_apple>"
const bow = "<sprite:item/bow>"
const heart = "<sprite:particles:heart>"
const player = "<head:%{name}> &f%{name}"
const row = (text = "", value?: string) => ({ text, value })

// A payment and a delivery share one five-second offer. Keep the same
// number of chevrons in every frame so the two traders stay put.
const transferTicks = [9, 6, 4, 4, 4, 4, 4, 6, 9]
function transfer(item: string, payment: boolean) {
  const trail = payment ? ["&f", "&a", "&2"] : ["&f", "&b", "&3"]
  return transferTicks
    .map((stay, position) => {
      const path = transferTicks.map((_, slot) => {
        if (slot === position) return item
        const color = trail[position - slot - 1] ?? "&8"
        return color + (payment ? "»" : "«")
      })
      return "[0;" + stay + ";0]" + (payment ? path : path.reverse()).join("")
    })
    .join("\n")
}

export function designFiles(index: number, name: string): Record<string, string> {
  if (!name.trim() || name.length > 32 || /[&§\n{}$%<>]/.test(name))
    throw Error("Use 1–32 plain characters for the server name in this preview.")
  if (index === shippedIndex) {
    if (name === shippedName) return shipped
    // Replace scalar values before serialising to keep quotes and YAML syntax literal.
    return Object.fromEntries(
      Object.entries(shipped).map(([file, source]) => {
        if (!file.endsWith(".yml") || !source.includes(shippedName)) return [file, source]
        const config = parse(source, (_key, value) =>
          typeof value === "string" ? value.replaceAll(shippedName, name) : value,
        )
        return [file, stringify(config, { lineWidth: 0 })]
      }),
    )
  }
  const files: Record<string, string> = Object.fromEntries(Object.entries(raw[index]))
  const get = (file: string) => parse(files[file + ".yml"])
  const put = (file: string, config: object) => {
    files[file + ".yml"] = stringify(config, { lineWidth: 0 })
  }
  const theme = themes[index]
  const classic = theme.motion === "Classic"
  const shadow = (text: string) => (classic ? text : "<shadow:#040613ff>" + text + "</shadow>")
  const common = {
    enabled: true,
    updateInterval: "100ms",
    textFormat: classic ? "legacy" : "mixed",
  }
  function track(id: string, lines: string) {
    files["animations/" + id + ".txt"] = lines
    return "${" + id + "}"
  }
  const cycle = (id: string, phases: string[], ticks = 100) =>
    track(id, phases.map((text) => "[0;" + ticks + ";0]" + text).join("\n"))
  const light = (id: string, text: string, motion = "Shine") =>
    track(id, frames(text, theme.colors, "OKLCH", motion, 2, "").lines)
  function gradient(id: string, colors: string[], precision: number) {
    put("gradients", { gradients: { [id]: { colorSpace: "OKLCH", colors, precision } } })
  }
  const title = classic
    ? track(
        "world-name",
        ["&6", "&e", "&f", "&e"]
          .map(
            (color, i) =>
              (i === 0 ? "[0;36;0]" : "[0;6;0]") + color + "[ &e" + name + " " + color + "]",
          )
          .join("\n"),
      )
    : track("world-name", frames(name, theme.colors, "OKLCH", theme.motion, theme.ticks, "").lines)

  const welcome = get("welcome-title")
  const greeting = get("welcome-actionbar")
  const list = get("player-list")
  const board = get("sidebar")
  let subtitle: string, action: string
  const badge = (icon: string, text: string) => icon + "  " + text + "  " + icon
  const tab = (heading: string, line: string, footer: string, updates: string[] | string) => {
    const rule = ["&2", "&6", "&3", "&d", "&e", "&6"][index] + "&m" + " ".repeat(9) + "&r"
    const left = classic ? track("left-to-right", directional["left-to-right"]) : rule
    const right = classic ? track("right-to-left", directional["right-to-left"]) : rule
    list.header = shadow(heading) + "\n" + left + "  " + line + "  " + right
    list.footer =
      footer + "\n" + (typeof updates === "string" ? updates : cycle("bulletin", updates))
  }
  function sidebar(heading: string, ...rows: ReturnType<typeof row>[]) {
    delete board.content
    board.title = shadow(heading)
    board.rows = rows
  }
  // The selector, item and prompt advance together in the downloaded files too.
  function spotlight(options: [string, string, string][]) {
    const rows = options.map(([icon, label], i) =>
      row(
        cycle(
          "slot-" + ["one", "two", "three"][i],
          options.map(
            (_, j) => (i === j ? "&e» " : "&8» ") + icon + (i === j ? " &e" : " &7") + label,
          ),
        ),
      ),
    )
    const prompt = cycle(
      "spotlight",
      options.map(([icon, label, tip]) => icon + " &e" + label + "  &7/  &f" + tip),
    )
    return { rows, prompt }
  }

  switch (designs[index]) {
    case "Economy": {
      const gates = cycle("gates", ["&a» &f" + name + " &a«", "&b» &f" + name + " &b«"], 40)
      const offers: [string, string, string][] = [
        [apple, "Golden apple", "4 emeralds"],
        [pearl, "Ender pearl", "6 emeralds"],
        [diamond, "Diamond", "8 emeralds"],
      ]
      // Each track yields the line to the other for half of the offer.
      const rest = "[0;" + transferTicks.reduce((sum, ticks) => sum + ticks) + ";0]&r"
      const payment = track("left-to-right", transfer(emerald, true) + "\n" + rest)
      const delivery = track(
        "right-to-left",
        offers.map(([item]) => rest + "\n" + transfer(item, false)).join("\n"),
      )
      tab(
        badge(emerald, gates),
        "&f%{online} adventurers online",
        "${shine:[0;2;0][0;20;0][0;32;0][&6;&f]Market day at the keep}",
        "&fSteve  " + payment + delivery + "  &fAlex",
      )
      subtitle = badge(emerald, "&fWelcome, &a%{name}")
      const menu = spotlight(offers)
      action = menu.prompt
      sidebar(
        light("market", "Castle market"),
        row(player, "&a%{ping} ms"),
        row(),
        row("%{gradient:[#7dffba,#62e7ff]Today's offers}"),
        ...menu.rows,
        row(),
        row("&fNext offer", "&e${countdown:5}s"),
      )
      break
    }
    case "Skyblock": {
      tab(badge(diamond, title), "&f%{world-online} islanders online", "&eYour first island", [
        "&fCatch a falling sapling",
        "&fSave your last dirt block",
        "&fLight up the platform",
      ])
      subtitle = badge(apple, "&fOne tree. &eOne island.")
      gradient("sunrise", ["#ff9b38", "#ffd34a", "#fffce7"], 40)
      action = pick + " &fGoal  &7/  ${gradient:[0;100;0][sunrise]Build a cobble generator}"
      sidebar(
        light("island", "My island"),
        row(player, "&eLv. %{level}"),
        row(heart + " &fHearts", "&c%{hearts}"),
        row(),
        row("%{gradient:[#ffe87e,#ffa94e]Location}"),
        row("&fAltitude", "&eY %{y}"),
        row(compass + " &e%{direction}"),
        row(),
        row(diamond + " &b%{biome}"),
      )
      put("boss-bars", {
        enabled: true,
        textFormat: "mixed",
        bars: {
          experience: {
            type: "persistent",
            text: xp + " &eLevel %{level}  &7/  &a%{xp-percentage}% XP",
            style: "solid",
            color: "green",
            progress: { current: "%{xp-percentage}", max: "100", transition: "500ms" },
          },
        },
      })
      break
    }
    case "KitPvP": {
      tab(badge(sword, "&b" + name), "&f%{world-online} in the arena", "&bFirst to three wins", [
        "&fLock in before the bell",
        "&fStay inside the ring",
        "&fWin three rounds",
      ])
      subtitle = badge(sword, "&fChoose your &bkit")
      const kits = [
        [sword, "Knight", "Close combat", "Block, then strike"],
        [bow, "Archer", "Long range", "Keep your distance"],
        [pearl, "Rogue", "Ambush", "Strike from behind"],
      ]
      const kit = cycle(
        "kit",
        kits.map(([icon, label]) => icon + " &b&l" + label),
      )
      action = cycle(
        "tactics",
        kits.map(([icon, label, , tip]) => icon + " &b" + label + "  &7/  &f" + tip),
      )
      gradient("frost", ["#40beff", "#3ae2e4", "#ffffff"], 32)
      sidebar(
        "${cgradient:[0;200;0][frost]Duel arena}",
        row(player, "&a%{ping} ms"),
        row(heart + " &fHearts", "&c%{hearts}"),
        row(),
        row(kit),
        row(
          cycle(
            "range",
            kits.map(([, , range]) => "&f" + range),
          ),
        ),
        row(
          cycle(
            "loadout",
            kits.map((_, i) => kits.map((_, j) => (i === j ? "&b===" : "&8===")).join(" ")),
          ),
        ),
      )
      put("boss-bars", {
        enabled: true,
        textFormat: "mixed",
        bars: {
          vitality: {
            type: "persistent",
            text: heart + " &b%{health} &f/ &b%{max-health}",
            style: "segmented-10",
            color: "red",
            progress: { current: "%{health}", max: "%{max-health}", transition: "300ms" },
          },
        },
      })
      break
    }
    case "Survival": {
      tab(badge(compass, title), "&fExploring with &d%{online} players", "&dLeave no trace", [
        "&fReplant what you cut",
        "&fLeave the bees a few flowers",
        "&fTake the paths through town",
      ])
      subtitle = "%{gradient:[#ffe8ef,#ffadbd]Exploring} &f%{biome}"
      gradient("blossom", theme.colors, 48)
      action = compass + " ${cycle:[0;100;0]blossom}Facing &f%{direction}  &7/  &f%{coordinates}"
      const journal = track(
        "journal",
        [
          frames("Field notes", theme.colors, "OKLCH", "Still", 60, "").lines,
          frames("Field notes", theme.colors, "OKLCH", "Type", 2, "").lines,
        ].join("\n"),
      )
      sidebar(
        journal,
        row(player, "&aLv. %{level}"),
        row(),
        row("&f%{dimension}"),
        row("&d%{biome}"),
        row("&fAltitude", "&dY %{y}"),
        row(),
        row(heart + " &c%{health}&7/&c%{max-health}"),
      )
      break
    }
    case "Minigames": {
      const arrows = track(
        "portals",
        files["animations/portals.txt"].replaceAll("&d", "&e").replaceAll("Orbit", () => name),
      )
      tab(
        badge(pearl, arrows),
        "&f%{world-online} in the lobby",
        "&e${marquee:[0;6;0][20]Choose a portal   »   Join a game   »   }",
        ["&fLast island standing", "&fRace across the rooftops", "&fDodge the arrows"],
      )
      subtitle = badge(pearl, "&fStep through a &eportal")
      const menu = spotlight([
        [diamond, "Sky Wars", "Left portal"],
        [apple, "Parkour", "Center portal"],
        [bow, "Bow Duel", "Right portal"],
      ])
      action = menu.prompt
      sidebar(
        light("lobby", "Now playing"),
        row(player, "&a%{ping} ms"),
        row(),
        ...menu.rows,
        row(),
        row(xp + " &fLevel", "&e%{level}"),
      )
      break
    }
    default: {
      const motto = track(
        "motto",
        ["Mine", "Craft", "Build"]
          .flatMap((word, i, words) => [
            "[0;40;0]" + word,
            "${text_delete:" + word + "}",
            "${text_write:" + words[(i + 1) % words.length] + "}",
          ])
          .join("\n"),
      )
      tab(title, "&a%{online} &fonline", "&6> &e" + motto + " &6<", [
        "&fBring a spare pickaxe",
        "&fKeep torches on the left",
        "&fNever dig straight down",
      ])
      subtitle = "&fWelcome, &e%{name}!"
      board.title = "&6[ &eMining log &6]"
      board.content = ["&f%{name}", "&aLevel &f%{level}", "", "&eHeight &fY %{y}", "&e%{direction}"]
        .reverse()
        .join("\n")
      action = "&6>  &e%{coordinates}  &6<"
    }
  }

  welcome.firstJoin = {
    enabled: true,
    delay: welcome.firstJoin.delay ?? "500ms",
    title: shadow(title),
    subtitle: shadow(subtitle),
    fadeIn: "5t",
    stay: "100t",
    fadeOut: "10t",
  }
  if (welcome.enabled) {
    welcome.title = shadow(title)
    welcome.subtitle = shadow(welcome.subtitle)
  }
  welcome.textFormat = common.textFormat
  greeting.firstJoin = { enabled: false }
  put("welcome-actionbar", greeting)
  put("welcome-title", welcome)
  put("actionbar", { ...common, text: shadow(action) })
  put("sidebar", { ...board, ...common })
  put("player-list", { ...list, ...common })
  return files
}
