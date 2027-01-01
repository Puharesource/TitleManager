import { mkdirSync, readFileSync, realpathSync, writeFileSync } from "node:fs"
import { join, posix } from "node:path"
import { fileURLToPath } from "node:url"
import { strToU8, zipSync } from "fflate"

const site = fileURLToPath(new URL("../", import.meta.url))
const name = "titlemanager-minecraft-config"
const skill = join(site, "../skills", name)
const output = join(site, "public/hud-designer")
const read = (file) => {
  const path = join(skill, file)
  if (realpathSync(path) !== join(realpathSync(skill), file))
    throw new Error(`Unexpected HUD symlink: ${file}`)
  return readFileSync(path, "utf8").replaceAll("\r\n", "\n").trimEnd()
}
const configuration = read("references/configuration.md")
const [, version] = configuration.match(/^# TitleManager (\S+) configuration$/m)
const expected = process.env.TITLEMANAGER_JVM_VERSION
if (expected && expected !== version) {
  throw new Error(
    `HUD reference targets ${version}, expected ${expected}. Regenerate the configuration guide.`,
  )
}
const snapshot = version.endsWith("-SNAPSHOT")
const tag = process.env.TITLEMANAGER_RELEASE_TAG || (snapshot ? null : `v${version}`)
if (tag && (snapshot ? !/^snapshot-[0-9a-f]+$/.test(tag) : tag.replace(/^v/, "") !== version)) {
  throw new Error(`HUD release tag ${tag} does not match ${version}`)
}
const release = snapshot && tag ? `${version} (${tag})` : version

// Keep release examples reproducible without making them the source for new requests.
const linked = new Set(["SKILL.md", "references/workflows.md"])
const markdown = new Map()
for (const file of linked) {
  if (!file.endsWith(".md")) continue
  const text = read(file).replace(/\[([^\]]+)\]\((?!https?:|#)([^)]+)\)/g, (_, label, target) => {
    const path = posix.join(posix.dirname(file), target)
    if (!/^(examples|references)\/[\w./-]+\.(md|txt|yml)$/.test(path)) {
      throw new Error(`Invalid HUD reference ${path} from ${file}`)
    }
    linked.add(path)
    return label + " (`" + path + "`)"
  })
  markdown.set(file, text)
}
// The catalogue links to highlights of each design. Include the full installation.
// These designs use split settings and Welcomes. Keep their existing filenames and greetings.
const splitFiles = [...configuration.matchAll(/^## `([\w-]+\.yml)`$/gm)]
  .map((match) => match[1])
  .filter(
    (file) =>
      !["welcome.yml", "config.yml", "placeholders.yml", "styles.yml", "icons.yml"].includes(file),
  )
for (const path of linked) {
  const design = path.match(/^examples\/designs\/[^/]+\//)
  if (design) for (const file of splitFiles) linked.add(design[0] + file)
}
const attachments = [...linked].filter((file) => file !== "SKILL.md").sort()

function fileBlock(file, label) {
  const language = file.endsWith(".yml") ? "yaml" : "text"
  return ["`" + label + "`", "```" + language, read(file), "```"].join("\n")
}

const instructions = markdown
  .get("SKILL.md")
  .replace(/^---\n[\s\S]*?\n---\n/, "")
  .trim()
const prompt = `Use https://titlemanager.tarkan.dev/ai/prompt.md to help me configure TitleManager ${release} for my server.\n`

mkdirSync(output, { recursive: true })
writeFileSync(join(output, "titlemanager-hud-prompt.txt"), prompt)

const reference =
  [
    `# TitleManager HUD Designer · TitleManager ${release}`,
    "This archive records the settings and examples for this release. For current instructions, use https://titlemanager.tarkan.dev/ai/prompt.md with a web-enabled assistant.",
    instructions,
    ...attachments.map((file) =>
      file.endsWith(".md") ? `## ${file}\n\n${markdown.get(file)}` : fileBlock(file, file),
    ),
  ].join("\n\n") + "\n"
writeFileSync(join(output, "titlemanager-hud-reference.md"), reference)

const skillUrl = `/hud-designer/${name}.zip`
const manifest = read("SKILL.md").replace(
  "# TitleManager HUD Designer",
  `# TitleManager HUD Designer · TitleManager ${release}`,
)
const files = { [`${name}/SKILL.md`]: strToU8(manifest + "\n") }
for (const file of attachments) files[`${name}/${file}`] = readFileSync(join(skill, file))
writeFileSync(join(output, name + ".zip"), zipSync(files, { mtime: new Date(2000, 0, 1) }))

const referenceUrl = "/hud-designer/titlemanager-hud-reference.md"
// Keep the previous filename available for existing release links.
const browse = prompt
writeFileSync(join(output, "titlemanager-hud-browse.txt"), browse)
mkdirSync(join(site, "src/generated"), { recursive: true })
writeFileSync(
  join(site, "src/generated/hud-chat.json"),
  JSON.stringify({ version, release, prompt, browse, referenceUrl, skillUrl }),
)
