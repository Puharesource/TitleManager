import { expect, test } from "vite-plus/test"
import { browserDeclarations } from "../browser-declarations"

const color = "export declare class OklchColor { get rgb(): number; }"
const gradient = "export declare class Gradient { sampleRgb(position: number): number; }"
const parse = "export declare function parse(value: string): OklchColor;"
const overload = "export declare function parse(value: unknown): OklchColor | null;"

test("the order of independent Kotlin exports does not change the browser API", () => {
  expect(browserDeclarations([color, gradient, parse].join("\n"))).toEqual(
    browserDeclarations([gradient, color, parse].join("\n")),
  )
})

test("changed, missing, duplicated and reordered overloads still fail verification", () => {
  const original = browserDeclarations([color, parse, overload].join("\n"))
  for (const changed of [
    [color.replace("number", "string"), parse, overload],
    [color, parse],
    [color, parse, parse, overload],
    [color, overload, parse],
  ]) {
    expect(browserDeclarations(changed.join("\n"))).not.toEqual(original)
  }
  expect(() => browserDeclarations("export declare class Broken {")).toThrow()
})
