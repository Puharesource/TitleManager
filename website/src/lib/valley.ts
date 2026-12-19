import { readFileSync } from "node:fs"

type Block = { x: number; y: number; right: number; bottom: number; paint: string; path: string }

// Batch non-overlapping pixel blocks into SVG paths at build time. An overlapping
// block always stays above those it covers, including translucent reflections.
function layers(source: string) {
  const rows: Block[][] = []
  for (const [, paint, path, left, top, width, height] of source.matchAll(
    /<path (fill="[^"]+" opacity="[^"]+") d="(M(-?\d+) (-?\d+)h(\d+)v(\d+)h-\d+z)"\/>/g,
  )) {
    const x = Number(left),
      y = Number(top)
    const right = x + Number(width),
      bottom = y + Number(height)
    const layer =
      1 +
      rows.findLastIndex((row) =>
        row.some((b) => x < b.right && y < b.bottom && right > b.x && bottom > b.y),
      )
    ;(rows[layer] ??= []).push({ x, y, right, bottom, paint, path })
  }
  return rows
    .map((row) => {
      const groups = new Map<string, string>()
      for (const { paint, path } of row) groups.set(paint, (groups.get(paint) ?? "") + path)
      return Array.from(groups, ([paint, path]) => "<path " + paint + ' d="' + path + '"/>').join(
        "",
      )
    })
    .join("")
}

export const valley = readFileSync("public/valley.svg", "utf8")
  .replace('width="1440" height="900"', 'width="100%" height="100%"')
  .replace(/(?:<path fill="[^"]+" opacity="[^"]+" d="M-?\d+ -?\d+h\d+v\d+h-\d+z"\/>)+/g, layers)
