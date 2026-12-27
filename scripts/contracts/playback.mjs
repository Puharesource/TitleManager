import { Content, Placeholders, ReactivePlayback, Request, placeholder, typewriter, richText }
  from "../../engine/playback/build/dist/js/productionLibrary/TitleManager-engine-playback.mjs"

const balances = new Map([["Alice", 5], ["Bob", 10]])
const registry = new Placeholders().provider("coins", name => balances.get(name))
const live = new ReactivePlayback(registry, () => null)
const balance = placeholder("coins")
const row = new Content((_, inputs) => ({content: inputs.display(balance), remainingMillis: null}))
const heading = typewriter(richText("Quest"), 50)
const observed = []
const record = value => observed.push(value.plainText())
live.watch("Alice", row, record)
live.watch("Bob", row, record)
live.watch("Alice", new Content(elapsed => heading.frameAt(elapsed)), record)
balances.set("Alice", 6)
live.changed("Alice", new Request("coins", null))
live.advanceTo(197)
if (observed.join("/") !== "5/10//6/Que" || live.nextWakeMillis !== 200) throw new Error(observed)
live.disconnect("Alice")
if (live.nextWakeMillis !== null) throw new Error("Stale deadline")
