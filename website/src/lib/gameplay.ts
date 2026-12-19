import { onAction } from "./actions"
import { choice } from "./choices"
import { timeline } from "./engine"
import { HudPreview, drawHud } from "./hud"
import { scenarios } from "./scenarios"

const game = document.getElementById("game")!
const trigger = document.getElementById("trigger")!
const pause = document.getElementById("pauseGame")!
const scene = choice("scenario")
const emerald = "<sprite:item/emerald>"
const diamond = "<sprite:item/diamond>"
const pearl = "<sprite:item/ender_pearl>"
const pick = "<sprite:item/diamond_pickaxe>"
const xp = "<sprite:item/experience_bottle>"
const apple = "<sprite:item/golden_apple>"
const compass = "<sprite:item/compass_16>"
const heart = "<sprite:particles:heart>"
const steve = "<head:Steve>"
const alex = "<head:Alex>"
const tracks = new Map<string, ReturnType<typeof timeline>["items"]>()
let selected: (typeof scenarios)[number] = scenarios[0]
let time = -1
let playing = false
let catchAt = -1
let last = 0

function effect(expression: string, ms: number) {
  let track = tracks.get(expression)
  if (!track) {
    track = timeline("${" + expression + "}").items
    tracks.set(expression, track)
  }
  return (track.find((frame) => ms < frame.endMilliseconds!) ?? track.at(-1)!).text
}
const duration = 6000
const clamp = (x: number) => Math.max(0, Math.min(x, 1))
const marker = (ms: number) => Math.round((10 * (1 - Math.cos((ms * Math.PI) / 1800))) / 2)
const inZone = (ms: number) => Math.abs(marker(ms) - 7) <= 2
function draw() {
  const hud = new HudPreview()
  const t = Math.max(0, time)
  const idle = time < 0
  const p = clamp(t / 4000)
  const done = t >= 4000
  const beat = Math.min(3, Math.floor(t / 1250))
  const run = (expr: string, start = 0) => effect(expr, Math.max(0, t - start))
  const board = (label: string, ...rows: string[]) =>
    hud.sidebar(
      label,
      rows,
      rows.map(() => ""),
    )
  const title = (message: string, sub: string) => hud.welcome(message, sub)
  const bar = (message: string, progress: number, color = "green") =>
    hud.bossBar(message, clamp(progress), color, "solid")
  const win = (text: string, sub: string) =>
    title(run("motion:[steps=split+flare~sparkle,ticks=1]" + text, 4000), sub)
  switch (selected[0]) {
    case "Trading": {
      const paid = t >= 2000
      if (idle)
        title(
          steve + " &a8 " + emerald + " &f» " + diamond + " " + alex,
          "&fSteve trades with Alex",
        )
      else if (done)
        win("Trade complete", steve + " &f+1 " + diamond + "   " + alex + " &a+8 " + emerald)
      else
        title(
          steve +
            " " +
            (paid
              ? run("transfer:[direction=reverse,ticks=3]" + diamond, 2000)
              : run("transfer:[ticks=3]" + emerald)) +
            " " +
            alex,
          paid ? "&fAlex sends a diamond" : "&fSteve pays &a8 emeralds",
        )
      hud.actionbar(
        emerald +
          " &fSteve  &a" +
          (paid ? 16 : 24) +
          "     " +
          emerald +
          " &fAlex  &a" +
          (paid ? 20 : 12),
      )
      break
    }
    case "Bed Wars":
      board(
        "&eBed Wars",
        "&cRed  " + (idle ? "&aBed" : "&f2 alive"),
        "&bBlue  &aBed",
        "&aLime  &72 alive",
      )
      if (idle) title("&cRed team", "&fProtect your bed")
      else if (done) win("Final life", heart + " &fStay with your team")
      else title(run("glitch:[colors=#ff515d/#ffb471]Bed destroyed"), "&fYou can no longer respawn")
      hud.actionbar(
        idle ? "&fRespawn available" : run("comet:[colors=#ff6060/#ffac52]Defend the bridge"),
      )
      break
    case "Bounty hunter":
      bar(alex + " &fAlex    &6" + (500 + beat * 50) + " coins", 0.08 + 0.92 * p, "yellow")
      if (done) win("Target found", alex + " &fAlex   &e6 blocks away")
      else title(run("radar:[width=10]3;8"), "&fFollow the bounty")
      hud.actionbar(
        compass +
          " &e" +
          ["East", "Northeast", "North", "Northwest"][beat] +
          "  &f" +
          Math.round(184 - 178 * p) +
          " blocks",
      )
      break
    case "Loot crates":
      if (idle) title("&dMystery crate", "&fOne key remaining")
      else if (done) win("Legendary", diamond + " &bDiamond   &f× 8")
      else
        title(
          run("roulette:[ticks=2]" + [apple, emerald, pearl, xp, diamond].join(";")),
          "&eRolling for a reward",
        )
      hud.actionbar(
        idle ? "&eUse your key" : done ? "&aReward claimed" : "&fCommon    &bRare    &dLegendary",
      )
      break
    case "Territory warfare": {
      const red = clamp(0.1 + 0.9 * p - 0.32 * Math.max(0, 1 - Math.abs(t - 2100) / 750))
      bar("&cRed    &fCourtyard    &bBlue", red, "red")
      if (done) win("Fort captured", "&cRed &fcontrols the courtyard")
      else
        title(
          "&c" + Math.round(red * 100) + "%  &b" + (100 - Math.round(red * 100)) + "%",
          t > 1450 && t < 2500 ? "&bBlue is pushing back" : "&fHold the capture point",
        )
      hud.actionbar(
        "&c" + "|".repeat(Math.round(red * 24)) + "&b" + "|".repeat(24 - Math.round(red * 24)),
      )
      break
    }
    case "Dungeon raid":
      bar("&dEnder Dragon", 0.58 - p * 0.25, "purple")
      if (done) win("Dodged!", "&aThe dragon is exposed")
      else if (t > 1200) title(run("heartbeat:[ticks=1]Dodge!", 1200), "&fDragon breath")
      else title("&dEnder Dragon", idle ? "&fEnter the arena" : "&dPhase two")
      hud.actionbar(
        done
          ? "&eStrike now"
          : run("progress:[width=22,colors=#ff674f/#ffe568]10;10") + " &fBreath",
      )
      break
    case "Parkour":
      bar("&eRoof run   &f" + (done ? "Finish" : "Checkpoint " + beat + " / 3"), p)
      if (done) win("Personal best", "&f24.81s    &a−0.39s")
      else
        title(
          "&e" + (24.81 * p).toFixed(2) + "s",
          ["&fStart line", "&c+0.24s", "&a−0.08s", "&a−0.21s"][beat],
        )
      hud.actionbar("&fBest time   &e25.20s")
      break
    case "Fishing": {
      const at = catchAt < 0 ? t : catchAt
      const pos = marker(at)
      const caught = catchAt >= 0 && inZone(at)
      if (idle) title("&bFishing", "&fWait for the green zone")
      else if (caught) title(run("sparkle:Salmon", at), "&eRare    &f4.8 kg")
      else if (catchAt >= 0 || t === duration) title("&7It got away", "&fTry another cast")
      else
        title(
          Array.from({ length: 11 }, (_, i) =>
            i === pos ? "&f&l|&r" : i >= 5 && i <= 9 ? "&a|" : "&8|",
          ).join(""),
          inZone(t) ? "&aReel in!" : "&fWait for a bite",
        )
      hud.actionbar(caught ? "&aNew fishing record" : "&bRiver fishing")
      break
    }
    case "Prison":
      bar("&eMine A   &f" + Math.round(980 + 20 * p) + " / 1,000", 0.98 + p * 0.02, "yellow")
      if (done) win("Rank B", "&fGold mine unlocked")
      else title(run("mining:[ticks=6]" + pick), "&e" + Math.ceil(20 * (1 - p)) + " blocks to go")
      hud.actionbar(done ? "&aWarp to Mine B" : pick + " &fStone quarry")
      break
    case "Hardcore":
      board(
        "&cParty",
        steve + " &fSteve",
        alex + (beat > 0 ? " &7Fallen" : " &fAlex"),
        "<head:Kai> &fKai",
      )
      if (beat === 0) title("&cThe Nether", "&fThree survivors")
      else if (done) win("Two remain", "&fStay together")
      else title(run("dissolve:Alex", 1250), "&cFell into lava")
      hud.actionbar(beat ? compass + " &fLast seen   &e82, 61, −243" : heart + " &fOne life each")
      break
    case "Skyblock":
      bar("&bIsland level", done ? 0.05 : 0.72 + 0.28 * p, "blue")
      if (done) win("Level 50", emerald + " &a+100 emeralds")
      else title(run("odometer:[ticks=2]42;50"), "&fIsland level")
      hud.actionbar(done ? "&eNext goal  &fBuild a mob farm" : diamond + " &fUpgrade your island")
      break
    case "Double XP":
      bar(xp + " &eCommunity goal", 0.7 + p * 0.3)
      if (done) win("Double XP", xp + " &fActive for everyone")
      else title(run("counter:700;1000"), "&fCrystals donated")
      hud.actionbar(
        done ? "&aEvent started   &f60 minutes left" : "&e1,000 crystals unlock double XP",
      )
      break
  }
  drawHud(game, hud, playing ? 100 : 0)
}
function controls() {
  const fishing = selected[0] === "Fishing"
  trigger.textContent =
    time < 0 ? selected[1] : playing && fishing && catchAt < 0 ? "Reel in" : "Replay scene"
  pause.hidden = time < 0 || time >= duration
  pause.textContent = playing ? "Pause scene" : "Resume scene"
}
function select() {
  selected = scenarios.find(([name]) => name === scene.value) ?? scenarios[0]
  document.getElementById("premise")!.textContent = selected[2]
  game.style.backgroundImage =
    "linear-gradient(#04061340,#04061340),url(/showcase/" + selected[3] + ".svg)"
  time = -1
  catchAt = -1
  playing = false
  tracks.clear()
  controls()
  draw()
}
scene.addEventListener("valuechange", () => queueMicrotask(select))
onAction(trigger, () => {
  if (playing && selected[0] === "Fishing" && catchAt < 0) {
    catchAt = time
    time = duration
    playing = false
  } else {
    time = 0
    catchAt = -1
    playing = true
    last = performance.now()
  }
  controls()
  draw()
})
onAction(pause, () => {
  playing = !playing
  last = performance.now()
  controls()
})
document.addEventListener("visibilitychange", () => {
  last = performance.now()
})
window.setInterval(() => {
  if (!playing || document.hidden) return
  const now = performance.now()
  const delta = now - last
  last = now
  // A scene can start before the first intersection notification after a deep link.
  const bounds = game.getBoundingClientRect()
  if (bounds.bottom <= 0 || bounds.top >= innerHeight) return
  time = Math.min(duration, time + delta)
  if (time === duration) {
    playing = false
    controls()
  }
  draw()
}, 100)
select()
