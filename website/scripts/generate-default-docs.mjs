import { mkdir, readFile, writeFile } from "node:fs/promises"
import { resolve } from "node:path"
import { dirname } from "node:path"
import { fileURLToPath } from "node:url"

const siteRoot = resolve(dirname(fileURLToPath(import.meta.url)), "..")
const repositoryRoot = resolve(siteRoot, "..")
const defaultsRoot = resolve(repositoryRoot, "apps/bukkit-plugin/src/main/resources")
const output = resolve(siteRoot, "manual/generated-defaults.mdx")
const files = [
  "DefaultConfigs/config.yml",
  "DefaultConfigs/placeholders.yml",
  "DefaultConfigs/player-list.yml",
  "DefaultConfigs/welcome.yml",
  "DefaultConfigs/welcome-title.yml",
  "DefaultConfigs/actionbar.yml",
  "DefaultConfigs/boss-bars.yml",
  "DefaultConfigs/welcome-actionbar.yml",
  "DefaultConfigs/sidebar.yml",
  "DefaultConfigs/gradients.yml",
  "DefaultConfigs/styles.yml",
  "DefaultConfigs/icons.yml",
  "DefaultConfigs/announcements.yml",
  "DefaultConfigs/integrations.yml",
  "DefaultConfigs/countdowns.yml",
  "DefaultAnimations/left-to-right.txt",
  "DefaultAnimations/right-to-left.txt",
]

let markdown = `---\nid: generated-defaults\ntitle: Generated Default Files\ndescription: Inspect the default YAML settings and animation files shipped in the TitleManager plugin.\n---\n\nThis page is generated from \`apps/bukkit-plugin/src/main/resources\` so the documentation stays aligned with the files shipped in the plugin jar.\n`

for (const file of files) {
  const source = resolve(defaultsRoot, file)
  const contents = await readFile(source, "utf8")
  const language = file.endsWith(".yml") ? "yaml" : "text"
  markdown += `\n## \`${file}\`\n\n\`\`\`${language}\n${contents.trimEnd()}\n\`\`\`\n`
}

await mkdir(dirname(output), { recursive: true })
await writeFile(output, markdown, "utf8")
