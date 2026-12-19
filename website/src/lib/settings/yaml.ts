import { isMap, isNode, isSeq, LineCounter, parseDocument, stringify } from "yaml"

type LineSpan = [first: number, afterLast: number]

export function yamlExample(config: Record<string, unknown>, paths: string[]) {
  const source = stringify(config, { lineWidth: 0, aliasDuplicateObjects: false })
  const lineCounter = new LineCounter()
  const document = parseDocument(source, { lineCounter })
  if (document.errors.length) throw document.errors[0]

  // Include the key even when a nested value starts on the following line.
  // The parser's exclusive end can point at the next key after a block.
  function lines(node: unknown, [part, ...rest]: string[], key?: unknown): LineSpan[] {
    if (!part) {
      if (!isNode(node) || !node.range) return []
      const start = isNode(key) && key.range ? key.range[0] : node.range[0]
      return [[lineCounter.linePos(start).line - 1, lineCounter.linePos(node.range[1] - 1).line]]
    }
    if (part === "[]") return isSeq(node) ? node.items.flatMap((item) => lines(item, rest)) : []
    if (!isMap(node)) return []
    return node.items.flatMap((pair) =>
      part === "*" || String(pair.key) === part ? lines(pair.value, rest, pair.key) : [],
    )
  }

  const ranges: Record<string, LineSpan[]> = {}
  for (const path of paths) {
    const found = lines(document.contents, path.replaceAll("[]", ".[]").split("."))
    if (found.length) ranges[path] = found
  }
  return { source, ranges }
}
