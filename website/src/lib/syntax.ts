import { createHighlighterCoreSync } from "shiki/core"
import { createJavaScriptRegexEngine } from "shiki/engine/javascript"
import yaml from "shiki/langs/yaml.mjs"

// These expressions also occur inside quoted and plain YAML scalars.
const placeholder = { match: "[$%]\\{[\\w.-]+\\}?", name: "support.function.tm" }
const expansion = { match: "%[\\w.-]+?_[^%\\s]+%", name: "support.function.tm" }
const tag = { match: "</?[a-zA-Z][\\w-]*", name: "entity.name.tag.tm" }
const expressions = [
  placeholder,
  expansion,
  tag,
  { match: "\\}", name: "support.function.tm" },
  { match: ">", name: "entity.name.tag.tm" },
  { match: "[&§]x(?:[&§][\\da-fA-F]){6}", name: "comment.color.tm" },
  { match: "[&§](?:#[\\da-fA-F]{6}|[a-fA-F0-9k-orK-ORxX])", name: "constant.character.tm" },
  { match: "#[a-fA-F0-9]{6,8}\\b", name: "constant.numeric.tm" },
  { match: "\\b[a-zA-Z]+(?==)", name: "variable.parameter.tm" },
  { match: "(?<==)\\d+\\b", name: "constant.numeric.tm" },
]

export const highlighter = createHighlighterCoreSync({
  engine: createJavaScriptRegexEngine(),
  langs: [
    {
      ...yaml[0],
      injections: {
        // Only intercept the start of an unquoted value. YAML owns flow-map
        // braces, block indicators and comments outside of strings.
        "L:source.yaml - string - comment": { patterns: [placeholder, expansion, tag] },
        "L:string": { patterns: expressions },
      },
    },
    {
      name: "titlemanager",
      scopeName: "source.titlemanager",
      patterns: [
        { match: "^/?tm\\b|(?<= )-[a-z]+", name: "keyword.control.tm" },
        { match: "(?<=^/tm )[a-z]+", name: "entity.name.function.tm" },
        { match: "[+~]", name: "keyword.operator.tm" },
        { match: "\\b[a-z]+(?=[+~])|(?<=[+~])[a-z]+", name: "entity.name.function.tm" },
        { match: "\\[\\d+;\\d+;\\d+\\]", name: "keyword.timing.tm" },
        ...expressions,
      ],
      repository: {},
    },
  ],
  themes: [
    {
      name: "titlemanager",
      type: "dark",
      colors: { "editor.foreground": "var(--ink)", "editor.background": "var(--panel)" },
      tokenColors: [
        { scope: "comment", settings: { foreground: "var(--syntax-comment)" } },
        { scope: "string", settings: { foreground: "var(--syntax-string)" } },
        {
          scope: ["keyword", "storage", "support.function.tm"],
          settings: { foreground: "var(--rose)" },
        },
        {
          scope: ["constant", "variable.language"],
          settings: { foreground: "var(--syntax-value)" },
        },
        {
          scope: ["entity.name", "support.type", "variable.parameter", "support.class"],
          settings: { foreground: "var(--link)" },
        },
      ],
    },
  ],
})

export type Language =
  | LiveLanguage
  | "java"
  | "kotlin"
  | "typescript"
  | "groovy"
  | "xml"
  | "shellscript"
export type LiveLanguage = "yaml" | "titlemanager"

// Keep real line breaks and trailing newlines for selection and clipboard copies.
export function tokens(source: string, lang: string) {
  const lines = highlighter.codeToTokensBase(source, { lang, theme: "titlemanager" })
  const breaks = source.match(/\r?\n/g) ?? []
  return lines.flatMap((line, i) => [
    ...(i ? [{ content: breaks[i - 1], color: undefined }] : []),
    ...line,
  ])
}
