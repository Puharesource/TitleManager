import assert from "node:assert/strict"
import { parseSync } from "oxc-parser"

// Kotlin/JS can emit independent exports in a different order on each build.
// Keep each declaration intact and preserve order within overloads and merged namespaces.
export function browserDeclarations(source: string) {
  const { program, errors } = parseSync("browser.d.mts", source)
  assert.deepEqual(errors, [])
  const declarations = new Map<string, string[]>()
  let end = 0
  for (const statement of program.body) {
    let name = ""
    if (statement.type === "ExportNamedDeclaration") {
      const item = statement.declaration
      assert(item && "id" in item && item.id?.type === "Identifier", "Expected a named export")
      name = item.id.name
    }
    const group = declarations.get(name) ?? []
    group.push(source.slice(end, statement.end).trimStart())
    declarations.set(name, group)
    end = statement.end
  }
  return { declarations, trailing: source.slice(end) }
}
