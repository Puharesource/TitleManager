import {
  Content, Placeholders, ReactivePlayback, Request, SidebarDefinition, SidebarState,
  placeholder, richText, typewriter,
} from "@titlemanager/sidebar"

const balances = new Map([["Alice", 10], ["Bob", 20]])
const worlds = new Map([["Alice", "Home"], ["Bob", "Home"]])
const inputs = new Placeholders<string>()
  .provider("coins", name => balances.get(name))
  .provider("world", name => worlds.get(name))

const label = (text: string) => new Content(() => ({ content: richText(text) }))
const field = (name: string) => new Content((_, values) => ({ content: values.display(placeholder(name))! }))
const title = typewriter(richText("Shop"), 50)
const heading = new Content(time => title.frameAt(time))
const rows = [
  { text: label("Coins"), value: field("coins") },
  { text: field("world") },
  { text: label("") },
  { text: label("Again") },
  { text: label("Again") },
]
const design = new SidebarDefinition(heading, rows)

function draw(name: string, state: SidebarState) {
  const values = [name, state.heading.plainText(), state.warning ? "basic" : "full"]
  for (let i = 0; i < state.rowCount; ++i) {
    const row = state.row(i)
    values.push([row.score, row.text.plainText(), row.value?.plainText() ?? "-"].join(":"))
  }
  const rowText = values.join("|")
  if (typeof document === "undefined") console.log(rowText)
  else document.body.append(rowText + "\n")
}

const live = new ReactivePlayback(inputs, () => null)
const alice = design.watch(live, "Alice", true, () => {})
live.advanceTo(175)
draw("Alice", alice.current)
draw("Bob", design.frameAt(175, inputs.evaluate("Bob"), false))
balances.set("Alice", 35)
live.changed("Alice", new Request("coins", null))
draw("Alice", alice.current)
worlds.set("Alice", "End")
live.changed("Alice", new Request("world", null))
draw("Alice", alice.current)
draw("Bob", design.frameAt(175, inputs.evaluate("Bob"), false))
alice.close()
const shorter = new SidebarDefinition(heading, rows.slice(0, -1))
draw("Alice", shorter.frameAt(175, inputs.evaluate("Alice"), true))
