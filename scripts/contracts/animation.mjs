import assert from "node:assert/strict"
import {
  AnimationEngine, ExtensionPoint, Frame, InlineIcon, RichStyle, richText, runs, typewriter
} from "../../engine/animation/build/dist/js/productionLibrary/TitleManager-engine-animation.mjs"

const key = new InlineIcon({ item: 12 }, "[key]")
const content = richText("e\u0301", RichStyle.empty().withItalic(true), [
  richText("", undefined, [], key), richText("!")
])
const reveal = typewriter(content, 50)
const first = reveal.startAt(1000)
const second = reveal.prepare().startAt(1050)
assert.equal(first.frameAt(1000).content.plainText(), "")
const resumed = first.frameAt(1148)
assert.equal(resumed.content.plainText(), "e\u0301[key]")
assert.equal(resumed.remainingMillis, 2)
const icon = runs(resumed.content).at(-1)
assert.equal(icon.element, key)
assert.equal(icon.style.italic, true)
assert.equal(first.frameAt(1050).content.plainText(), "e\u0301")
first.close()
assert.throws(() => first.frameAt(1200))
assert.equal(second.frameAt(1148).content.plainText(), "e\u0301")
assert.equal(second.frameAt(1200).remainingMillis, null)
assert.throws(() => reveal.frameAt(Number.MAX_SAFE_INTEGER + 1))
assert.throws(() => reveal.frameAt(0.5))

const engine = new AnimationEngine()
const owner = engine.owner()
owner.effect("quest:delay", (text, step) => elapsed =>
  elapsed < step ? new Frame(richText(""), step - elapsed) : new Frame(text, null), ["delay"])
const renderers = new ExtensionPoint()
owner.register(renderers, "quest:panel", text => text.plainText())
assert.throws(() => owner.effect("quest:other", () => null, ["typewriter"]))
const delay = engine.define("delay", content, 50)
assert.equal(delay.frameAt(49).remainingMillis, 1)
assert.equal(delay.frameAt(50).content, content)
assert.equal(engine.find(renderers, "quest:panel")(content), "e\u0301[key]!")
owner.close()
assert.throws(() => engine.define("delay", content, 50))
assert.equal(engine.find(renderers, "quest:panel"), null)
assert.equal(engine.define("typewriter", content, 50).frameAt(50).content.plainText(), "e\u0301")
engine.close()
