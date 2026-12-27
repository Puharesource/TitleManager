import {
  Content,
  Placeholders,
  SidebarDefinition,
  placeholder,
  richText,
  typewriter,
} from "@titlemanager/sidebar"

const title = typewriter(richText("Shop"), 50).prepare()
const inputs = new Placeholders<string>()
  .provider("coins", (name) => (name === "Alice" ? 10 : 20))
  .provider("world", () => "Home")

const label = (text: string) => new Content(() => ({ content: richText(text) }))
const field = (name: string) =>
  new Content((_, values) => ({ content: values.display(placeholder(name))! }))

const heading = new Content((time) => title.frameAt(time))
const design = new SidebarDefinition(heading, [
  { text: label("Coins"), value: field("coins") },
  { text: field("world") },
  { text: label("") },
  { text: label("Again") },
  { text: label("Again") },
])

export function shop(player: "Alice" | "Bob", elapsed: number) {
  const customValues = player === "Alice"
  return design.frameAt(elapsed, inputs.evaluate(player), customValues)
}
