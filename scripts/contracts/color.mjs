import { Gradient, parseColorRgb } from "../../engine/color/build/dist/js/productionLibrary/TitleManager-engine-color.mjs"
import { GradientSampler, NamedGradient, OklchColor, TitleManagerCoreApi } from "../../minecraft/core/build/dist/js/productionLibrary/TitleManager-minecraft-core.mjs"

function equal(actual, expected) {
  if (actual !== expected) throw new Error(`Expected ${expected}, got ${actual}`)
}

const api = TitleManagerCoreApi.getInstance()
const red = "oklch(62.795536% .2576833 29.23388)"
equal(parseColorRgb(red), 0xff0000)
equal(api.parseColor(red) instanceof OklchColor, true)
for (const [mode, stops, position, expected] of [
  ["RGB", [red, "#00ff00"], 1 / 3, 0xa95500],
  ["HSL", [red, "#0000ff"], .5, 0xff00ff],
  ["HSL Long", [red, "#0000ff"], .5, 0x00ff00],
  ["OKLCH", ["#ff0000", "oklch(.6 .5 30)", "#bbbbbb"], .75, 0xff624e],
  ["OKLCH Long", ["oklch(.7 .1 0)", "oklch(.7 .1 0)"], .25, 0xb79c51],
  ["OKLCH Long", ["#000000", "#ffffff"], .5, 0x636363],
]) {
  equal(new Gradient(stops, mode).sampleRgb(position), expected)
  const forwarded = api.createGradient(stops, mode)
  equal(forwarded instanceof GradientSampler, true)
  equal(forwarded.sampleRgb(position), expected)
}

const black = "§x§0§0§0§0§0§0"
const white = "§x§f§f§f§f§f§f"
equal(api.formatLegacyGradient("[#000000,#ffffff]AB"), `${black}A§x§7§f§7§f§7§fB`)
equal(api.formatLegacyGradient("[oklch,#000000,#ffffff]A🚀"), `${black}A${white}🚀`)
const loop = new NamedGradient(["#000000", "#ffffff"], "OKLCH Long")
equal(loop.renderFrame("AB", "", loop.sampleColors(2, false), 0), `${black}A§x§6§3§6§3§6§3B`)
