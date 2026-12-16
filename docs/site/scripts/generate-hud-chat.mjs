import { mkdirSync, readFileSync, readdirSync, writeFileSync } from "node:fs";
import { join, posix } from "node:path";
import { fileURLToPath } from "node:url";

const site = fileURLToPath(new URL("../", import.meta.url));
const skill = join(site, "../../skills/titlemanager-minecraft-config");
const output = join(site, "static/hud-designer");
const read = (file) => readFileSync(join(skill, file), "utf8").replaceAll("\r\n", "\n").trimEnd();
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

function filesIn(directory) {
  return readdirSync(join(skill, directory), { recursive: true })
    .map((path) => directory + "/" + path.replaceAll("\\", "/"))
    .filter((path) => /\.(txt|yml|md)$/.test(path))
    .sort();
}

function fileBlock(file, label) {
  const language = file.endsWith(".yml") ? "yaml" : "text";
  return ["`" + label + "`", "```" + language, read(file), "```"].join("\n");
}

// The first paragraph under each skill heading is the standalone chat instruction.
// Keep detailed explanations and links to skill files in subsequent paragraphs.
const instructions = read("SKILL.md").replace(/^---\n[\s\S]*?\n---\n/, "").trim();
const essentials = instructions.split(/(?=^#{2,3} )/m).slice(1)
  .map((section) => section.trim().split("\n\n").slice(0, 2).join("\n\n"));
const compatibility = configuration.slice(configuration.indexOf("## Minecraft compatibility"));
const example = "examples/designs/ravnborg";
const prompt = [
  `Act as TitleManager HUD Designer for TitleManager ${release}. Use this inline guide offline. Ask what I want to change or create. Use only documented or verified syntax. If details are missing, ask for matching redacted examples.`,
  ...essentials,
  compatibility,
  "## Fresh install example\n\nAdapt these files under `plugins/TitleManager/` to my design and language.",
  ...filesIn(example).map((file) => fileBlock(file, file.slice(example.length + 1))),
].join("\n\n") + "\n";

mkdirSync(output, { recursive: true });
writeFileSync(join(output, "titlemanager-hud-prompt.txt"), prompt);

const attachments = [...filesIn("references"), ...filesIn("examples")];

function inlineLinks(file, markdown) {
  return markdown.replace(/\[([^\]]+)\]\((?!https?:|#)([^)]+)\)/g, (_, label, target) => {
    const path = posix.join(posix.dirname(file), target);
    if (!attachments.includes(path)) throw new Error(`Missing HUD reference ${path} from ${file}`);
    return label + " (`" + path + "`)";
  });
}

const reference = [
  `# TitleManager HUD Designer · TitleManager ${release}`,
  "Attach this reference to your chat and ask “Use this guide to help me configure my HUD.” Describe your goal and installed release. If uploads are unavailable, paste the offline prompt or the relevant sections. Redact private details first.",
  "All referenced files are included below. Search for their paths within this document.",
  inlineLinks("SKILL.md", instructions),
  ...attachments.map((file) => file.endsWith(".md")
    ? `## ${file}\n\n${inlineLinks(file, read(file))}`
    : fileBlock(file, file)),
].join("\n\n") + "\n";
writeFileSync(join(output, "titlemanager-hud-reference.md"), reference);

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
writeFileSync(join(site, ".generated/hud-chat.json"), JSON.stringify({ version, prompt, browse, referenceUrl }));
