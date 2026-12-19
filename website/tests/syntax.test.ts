import { expect, test } from "vite-plus/test"
import reference from "../src/generated/reference.json"
import { tokens } from "../src/lib/syntax"

test("Shiki preserves the exact configuration, including comments and line endings", () => {
  for (const source of [
    ...reference.map((file) => file.example).filter(Boolean),
    "title: Hello\r\n\r\n# test\r\n",
    'subtitle: "<head:%{name}> &fWelcome!"\n',
  ]) {
    expect(
      tokens(source, "yaml")
        .map((t) => t.content)
        .join(""),
    ).toBe(source)
  }
})

test("TitleManager expressions coexist with YAML comments and inline maps", () => {
  const source = [
    "timings: { fadeIn: 5t, stay: 60t }",
    "title: ${wave:[ticks=3]Hello}",
    'subtitle: "Welcome, %{name}!"',
    'text: "%{name} / %statistic_mob_kills%"',
    "# Keep %{name}",
  ].join("\n")
  const parts = tokens(source, "yaml")
  const color = (text: string) => parts.find((t) => t.content === text)?.color
  expect(color("title")).toBe("var(--link)")
  expect(color("${wave")).toBe("var(--rose)")
  expect(color("%{name}")).toBe("var(--rose)")
  expect(color("%statistic_mob_kills%")).toBe("var(--rose)")
  expect(color("# Keep %{name}")).toBe("var(--syntax-comment)")
})
