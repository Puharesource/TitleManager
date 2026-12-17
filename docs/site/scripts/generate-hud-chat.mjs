import { mkdirSync, readFileSync, realpathSync, writeFileSync } from "node:fs";
import { join, posix } from "node:path";
import { fileURLToPath } from "node:url";
import { strToU8, zipSync } from "fflate";

const site = fileURLToPath(new URL("../", import.meta.url));
const name = "titlemanager-minecraft-config";
const skill = join(site, "../../skills", name);
const output = join(site, "static/hud-designer");
const read = (file) => {
  const path = join(skill, file);
  if (realpathSync(path) !== join(realpathSync(skill), file)) throw new Error(`Unexpected HUD symlink: ${file}`);
  return readFileSync(path, "utf8").replaceAll("\r\n", "\n").trimEnd();
};
const configuration = read("references/configuration.md");
const [, version] = configuration.match(/^# TitleManager (\S+) configuration$/m);
const expected = process.env.TITLEMANAGER_JVM_VERSION;
if (expected && expected !== version) {
  throw new Error(`HUD reference targets ${version}, expected ${expected}. Regenerate the configuration guide.`);
}
const snapshot = version.endsWith("-SNAPSHOT");
const tag = process.env.TITLEMANAGER_RELEASE_TAG || (snapshot ? null : `v${version}`);
if (tag && (snapshot ? !/^snapshot-[0-9a-f]+$/.test(tag) : tag.replace(/^v/, "") !== version)) {
  throw new Error(`HUD release tag ${tag} does not match ${version}`);
}
const release = snapshot && tag ? `${version} (${tag})` : version;

// Only publish files reached from SKILL.md. Ignore local drafts and backups.
const linked = new Set(["SKILL.md"]);
const markdown = new Map();
for (const file of linked) {
  if (!file.endsWith(".md")) continue;
  const text = read(file).replace(/\[([^\]]+)\]\((?!https?:|#)([^)]+)\)/g, (_, label, target) => {
    const path = posix.join(posix.dirname(file), target);
    if (!/^(examples|references)\/[\w./-]+\.(md|txt|yml)$/.test(path)) {
      throw new Error(`Invalid HUD reference ${path} from ${file}`);
    }
    linked.add(path);
    return label + " (`" + path + "`)";
  });
  markdown.set(file, text);
}
// The catalogue links to highlights of each design. Include the full installation.
// These designs use split Welcomes. Installing welcome.yml would override their greetings.
const splitFiles = [...configuration.matchAll(/^## `([\w-]+\.yml)`$/gm)].map((match) => match[1])
  .filter(file => file !== "welcome.yml");
for (const path of linked) {
  const design = path.match(/^examples\/designs\/[^/]+\//);
  if (design) for (const file of splitFiles) linked.add(design[0] + file);
}
const attachments = [...linked].filter((file) => file !== "SKILL.md").sort();

function fileBlock(file, label) {
  const language = file.endsWith(".yml") ? "yaml" : "text";
  return ["`" + label + "`", "```" + language, read(file), "```"].join("\n");
}

// The first paragraph under each skill heading is the standalone chat instruction.
// Keep detailed explanations and links to skill files in subsequent paragraphs.
const instructions = markdown.get("SKILL.md").replace(/^---\n[\s\S]*?\n---\n/, "").trim();
const essentials = instructions.split(/(?=^#{2,3} )/m).slice(1)
  .map((section) => section.trim().split("\n\n").slice(0, 2).join("\n\n"));
const compatibility = configuration.slice(configuration.indexOf("## Minecraft compatibility"));
const example = "examples/designs/ravnborg";
const prompt = [
  `Act as TitleManager HUD Designer for TitleManager ${release}. Use this inline guide offline. Ask what I want to change or create. Use only documented or verified syntax. If details are missing, ask for matching redacted examples.`,
  ...essentials,
  compatibility,
  "## Fresh install example\n\nAdapt these files under `plugins/TitleManager/` to my design and language.",
  ...attachments.filter((file) => file.startsWith(example + "/")).map((file) => fileBlock(file, file.slice(example.length + 1))),
].join("\n\n") + "\n";

mkdirSync(output, { recursive: true });
writeFileSync(join(output, "titlemanager-hud-prompt.txt"), prompt);

const reference = [
  `# TitleManager HUD Designer · TitleManager ${release}`,
  "Attach this reference to your chat and ask “Use this guide to help me configure my HUD.” Describe your goal and installed release. If uploads are unavailable, paste the offline prompt or the relevant sections. Redact private details first.",
  "All referenced files are included below. Search for their paths within this document.",
  instructions,
  ...attachments.map((file) => file.endsWith(".md")
    ? `## ${file}\n\n${markdown.get(file)}`
    : fileBlock(file, file)),
].join("\n\n") + "\n";
writeFileSync(join(output, "titlemanager-hud-reference.md"), reference);

const skillUrl = `/hud-designer/${name}.zip`;
const manifest = read("SKILL.md").replace("# TitleManager HUD Designer", `# TitleManager HUD Designer · TitleManager ${release}`);
const files = { [`${name}/SKILL.md`]: strToU8(manifest + "\n") };
for (const file of attachments) files[`${name}/${file}`] = readFileSync(join(skill, file));
writeFileSync(join(output, name + ".zip"), zipSync(files, { mtime: new Date(2000, 0, 1) }));

const referenceUrl = "/hud-designer/titlemanager-hud-reference.md";
const releases = "https://github.com/Puharesource/TitleManager/releases/download";
const source = tag
  ? `${releases}/${tag}/titlemanager-hud-reference.md`
  : `https://titlemanager.tarkan.dev${referenceUrl}`;

const browse = [
  `Act as TitleManager HUD Designer for TitleManager ${release}. Before suggesting files, follow this guide.\n${source}`,
  "Confirm my plugin release (/tm version), Minecraft server and clients. Verify the guide matches, including the snapshot build. If the link fails or releases differ, say so and ask me to attach or paste the matching reference or offline prompt before version-sensitive edits.",
  "Request only redacted data. Get explicit permission before live server access or external transfers. Offer local Viewer Replay with consent or a text mockup. Revise from feedback and revalidate the export when possible. Without tools give complete labelled text and manual steps. Report only edits, previews and checks actually performed.",
].join("\n") + "\n";
writeFileSync(join(output, "titlemanager-hud-browse.txt"), browse);
mkdirSync(join(site, ".generated"), { recursive: true });
writeFileSync(join(site, ".generated/hud-chat.json"), JSON.stringify({ version, release, prompt, browse, referenceUrl, skillUrl }));
