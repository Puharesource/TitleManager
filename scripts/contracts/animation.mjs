import assert from "node:assert/strict"
import {
  InlineIcon, RichStyle, richText, runs, typewriter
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
