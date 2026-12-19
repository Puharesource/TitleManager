// Orthographic, stepped silhouettes. Repeatable per scene and independent of browser timing.
import { writeFileSync } from "node:fs"
const skies = [
  ["#152051", "#b16cbe", "#ffb754", "#5b3869", "#291d48", "#171435"],
  ["#2141b3", "#3aa4ef", "#f0fbff", "#6babe3", "#43599c", "#233365"],
  ["#210e38", "#a72d53", "#ff8144", "#952c3b", "#581736", "#280e26"],
  ["#163660", "#489596", "#ffeaa4", "#4d9882", "#166360", "#0c363d"],
  ["#130c3d", "#6426ae", "#cf76ff", "#562279", "#341765", "#170d32"],
  ["#215fd7", "#56bdff", "#defaef", "#5196ab", "#47733b", "#213d44"],
]
// The same landscapes at dusk. Keep the sky and terrain behind the HUD legible
// as silhouettes, with the brightest light above the welcome lettering.
export const showcaseSkies = [
  ["#151436", "#662d72", "#d55b78", "#492453", "#2f194b", "#160f30"],
  ["#101754", "#123b87", "#3e7ad2", "#214b8e", "#193776", "#0f204e"],
  ["#1d0a31", "#8c1f47", "#ee553c", "#721734", "#48102e", "#260d27"],
  ["#0b2347", "#17616a", "#ebac7a", "#164642", "#103638", "#07242c"],
  ["#100a38", "#4d198c", "#c84bd8", "#4b1867", "#29145d", "#140932"],
  ["#153b94", "#20528e", "#b77d63", "#264e78", "#215143", "#122c37"],
]

export function landscape(scene: number, showcase = false) {
  const [night, sky, horizon, far, mid, near] = (showcase ? showcaseSkies : skies)[scene]
  let seed = 275 + scene
  const random = (max: number) =>
    Math.floor(((seed = (seed * 16807) % 2147483647) / 2147483647) * max)
  let art =
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 360 180" shape-rendering="crispEdges"><defs><linearGradient id="sky" x2="0" y2="1"><stop stop-color="' +
    night +
    '"/><stop offset=".46" stop-color="' +
    sky +
    '"/><stop offset=".82" stop-color="' +
    horizon +
    '"/></linearGradient></defs>'
  function block(x: number, y: number, w: number, h: number, c: string, alpha = 1) {
    art +=
      '<path d="M' +
      Math.round(x) +
      " " +
      Math.round(y) +
      "h" +
      w +
      "v" +
      h +
      "h-" +
      w +
      'Z" fill="' +
      c +
      '"' +
      (alpha === 1 ? "" : ' opacity="' + alpha + '"') +
      "/>"
  }
  block(0, 0, 360, 180, "url(#sky)")
  for (let j = 0; j < 90; j++)
    block(random(360), random(showcase ? 49 : 90), 1, 1, "#ffffff", showcase ? 0.28 : 0.4)
  for (let j = 0; j < 21; j++)
    block(
      random(360),
      18 + random(showcase ? 37 : 73),
      6 + random(43),
      1 + random(3),
      "#ffefe1",
      0.19,
    )
  const sunX = showcase ? [89, 240, 75, 244, 79, 244] : [200, 139, 161, 182, 154, 192]
  const sunY = showcase ? [31, 22, 38, 28, 25, 24] : [42, 42, 42, 62, 42, 42]
  block(sunX[scene], sunY[scene], 23, 23, "#fffada", 0.9)
  function tree(x: number, y: number, h: number, c: string) {
    block(x - 1, y - h, 3, h, c)
    for (let k = 0; k < 6; k++) {
      const w = 1 + Math.ceil(h * k * 0.045)
      block(x - w, y - h + k * h * 0.115, w * 2, Math.ceil(h * 0.15), c)
    }
  }
  function tower(x: number, y: number, h: number, w: number, roof: boolean) {
    block(x - w, y - h, 2 * w, h, near)
    block(x - w, y - h, w, h, mid)
    block(x - w - 2, y - h, w * 2 + 4, 4, near)
    if (roof) {
      for (let k = 0; k <= w + 2; k++) block(x - w - 3 + k, y - h - 2 * k, 2 * (w + 3 - k), 2, near)
      block(x, y - h - w * 2 - 12, 1, 9, near)
      block(x + 1, y - h - w * 2 - 12, 8, 4, showcase ? "#a92461" : "#ff4964")
    } else for (let k = -w; k <= w; k += 5) block(x + k, y - h - 4, 3, 4, near)
    for (let j = 8; j < h - 5; j += 10)
      for (let k = -w + 3; k < w; k += 6) {
        const lamp = showcase && y - h + j < 143 ? "#913722" : "#ffd88a"
        block(x + k, y - h + j, 2, 4, random(4) ? lamp : near)
      }
  }
  for (let layer = 0; layer < 2; layer++) {
    const color = layer ? mid : far
    for (let x = 0; x < 360; x += 4) {
      const y = Math.round(
        98 + layer * 26 + sin(x / 19) * 9 + cos(x / 7) * 4 + random(6) - Math.abs(x - 180) * 0.18,
      )
      block(x, y, 4, 180 - y, color)
      if (scene === 3 || scene === 5) tree(x, y, random(23) + 7, color)
    }
  }
  function sin(n: number) {
    return Math.sin(n)
  }
  function cos(n: number) {
    return Math.cos(n)
  }
  if (scene === 0) {
    tower(183, 153, 83, 10, true)
    tower(160, 150, 62, 7, true)
    tower(199, 150, 51, 6, true)
    tower(145, 152, 45, 5, true)
  }
  if (scene === 1) {
    for (const [x, y, w] of [
      [137, 68, 16],
      [223, 52, 10],
      [183, 99, 31],
      [80, 91, 32],
      [297, 103, 30],
    ]) {
      for (let j = -w; j < w; j += 3) {
        block(x + j, y, 3, Math.max(3, Math.floor(w - Math.abs(j) + random(7))), near)
        block(x + j, y - 4, 3, 5, showcase ? "#155d6d" : "#76eabc")
      }
      tree(x, y - 4, w, mid)
      block(x + w - 9, y, 3, 80, showcase ? "#246395" : "#8de4ff", 0.76)
    }
  }
  if (scene === 2) {
    block(0, 113, 360, 67, showcase ? "#a22c29" : "#ed5c2d")
    for (let i = 0; i < 95; i++)
      block(random(360), 116 + random(50), random(19) + 2, 2, showcase ? "#bc451f" : "#ffbf43")
    tower(142, 132, 79, 11, false)
    tower(218, 132, 79, 11, false)
    block(142, 98, 76, 6, near)
    for (let i = 0; i < 9; i++) block(142 + i * 9, 88, 2, 12, near)
  }
  if (scene === 3) {
    block(0, 119, 360, 61, showcase ? "#0a2e3b" : "#64a4aa")
    for (let i = 0; i < 110; i++)
      block(random(360), 120 + random(50), 1 + random(17), 1, "#ffecb4", showcase ? 0.065 : 0.5)
    tree(141, 140, 106, near)
    tree(218, 132, 77, near)
    tree(153, 139, 55, near)
  }
  if (scene === 4) {
    const rim = showcase ? ["#8b29a8", "#4c54b0"] : ["#fa5af1", "#6deaff"]
    for (let i = 0; i < 3; i++) {
      const x = [180, 139, 221][i],
        y = i ? 87 : 64,
        w = i ? 12 : 19
      block(x - w, y, w * 2, 66, near)
      block(x - w + 4, y + 4, w * 2 - 8, 56, rim[i ? 1 : 0])
      block(x - w + 7, y + 6, w * 2 - 14, 52, showcase ? "#4c1b96" : "#7431c6")
      for (let j = 0; j < 58; j++)
        block(x - w + random(w * 2), y - 13 + random(70), 1, 2, "#ffe9fe", showcase ? 0.12 : 0.68)
    }
  }
  if (scene === 5) {
    for (let i = 0; i < 5; i++) {
      const x = 130 + i * 23
      block(x, 117 - i * 4, 24, 52, "#8b553d")
      block(x, 112 - i * 4, 24, 8, showcase ? "#477129" : "#91cf41")
    }
    block(171, 59, 9, 51, "#684033")
    block(149, 49, 53, 33, showcase ? "#1c583d" : "#318549")
    block(157, 38, 38, 16, showcase ? "#3e702a" : "#7ebd44")
    block(149, 49, 15, 28, showcase ? "#2f612f" : "#559d32")
  }
  for (let x = 0; x < 360; x += 5) {
    const y = Math.round(153 - Math.abs(x - 180) * 0.14 + random(7))
    block(x, y, 5, 180 - y, near)
    if (Math.abs(x - 180) > 55 && random(3) === 0) tree(x, y, 15 + random(52), near)
    if (scene !== 5) block(x, y + random(16), 1, 1, horizon)
  }
  return art + "</svg>"
}

if (import.meta.main) {
  for (const scene of skies.keys())
    writeFileSync("public/world-" + scene + ".svg", landscape(scene))
}
