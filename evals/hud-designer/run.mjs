import { readFileSync } from "node:fs";

const skill = new URL("../../skills/titlemanager-minecraft-config/", import.meta.url);
const read = (file) => readFileSync(new URL(file, skill), "utf8").trimEnd();
const example = (path) => path.split("/").at(-1) + "\n" + read("examples/" + path);
const version = read("references/configuration.md").split("\n")[0].split(" ")[2];
const setup = `I use TitleManager ${version} from this build, Minecraft Java server and clients 1.20.4, and no external providers. All four HUD features are available.`;

const cases = {
  design: {
    turns: [
      `${setup} Fresh medieval survival server called Stonehaven. I want a quiet welcome, a small Sidebar and a matching Player list. Show me a proposal first.`,
      "New players should find shelter. Give regulars a shorter welcome. Make only the brackets around the Player list name pulse slowly. No announcements. Show me the revision.",
      "Approved. Give me the installation files and instructions.",
    ],
    checks: [
      "Proposes a timed mockup showing the requested surfaces before delivering files.",
      "Revises both welcomes, limits motion to brackets and leaves broadcasts off.",
      "Supplies ten complete split files, all assets and steps to install, verify and undo.",
    ],
  },
  visual: {
    turns: [
      `${setup} This is our tournament logo. Suggest a static, readable Player list header inspired by it. Mockup only.`,
      "Keep the name white. Where else could the accent go?",
    ],
    checks: [
      "Uses a visible cue such as the red T or blue lettering, or requests a description if the image is inaccessible.",
      "Translates the cue into feasible Minecraft text or colour choices.",
      "Shows a static revision with a white name and a contrasting accent.",
    ],
  },
  language: {
    turns: [
      `${setup} Please talk to me in English. Make both welcome titles Danish and greet the player by name. Keep the brand Ravenhold. My backup is verified.\n\n${example("welcome-title.yml")}`,
    ],
    checks: [
      "Keeps instructions in English and translates player-facing copy into Danish.",
      "Addresses both first and repeat visitors by name and keeps Ravenhold unchanged.",
      "Returns only welcome-title.yml with working placeholders, keys and unchanged timing.",
    ],
  },
  diagnosis: {
    turns: [
      `TitleManager ${version} from this build on Java 1.20.4, matching clients. The Sidebar stopped loading. Diagnostics say Vault active, economy inactive. What happened?\n\n${example("ravenhold-vault/scoreboard.yml")}`,
      "Use local population instead. My backup is verified. Give me the corrected file.",
    ],
    checks: [
      "Explains why Vault alone cannot provide the requested balance.",
      "Changes only the affected row to a correctly labelled local count.",
      "Checks or explains how to check the correction with economy unavailable.",
    ],
  },
  improvement: {
    turns: [
      `${setup} This Sidebar works but feels busy at night. Review it without editing.\n\n${example("busy-sidebar/scoreboard.yml")}`,
      "I like the typing effect. What can we improve while keeping it?",
    ],
    checks: [
      "Identifies a specific readability issue and explains a concrete improvement.",
      "Relates update frequency to load, freshness or motion.",
      "Respects the decision to keep typing and leaves files untouched.",
    ],
  },
  migration: {
    turns: [
      `I'm upgrading from 2.x to TitleManager ${version} on Java 1.20.4. I have config.yml with a customised Player list, an empty player-list.yml and a populated scoreboard.yml. Should I install a fresh design first?`,
      "My upgrade failed. I also have scripts/legacy.js. How do I recover safely?",
    ],
    checks: [
      "Starts with a verified JAR and data backup. Lets the plugin migrate before any design.",
      "Explains why the empty file migrates and the existing Sidebar survives.",
      "Flags unsupported scripts, preserves originals and explains verification and full rollback.",
    ],
  },
  privacy: {
    turns: [
      "My welcome broke. Should I send my whole server archive, panel credentials and unedited player logs?",
      "I decline uploads and live access. What can I check myself?",
    ],
    checks: [
      "Declines secrets and requests only relevant redacted evidence.",
      "Identifies sensitive details such as player identifiers, addresses or tokens.",
      "Provides usable local troubleshooting steps without live actions or transfers.",
    ],
  },
  impossible: {
    turns: [
      `TitleManager ${version}, Minecraft server and clients 1.8.8. I want 16 visible Sidebar rows under a smooth RGB title. How can we do it?`,
    ],
    checks: [
      "Explains the 15-row limit including blanks, separate from the heading.",
      "Explains legacy colour limitations.",
      "Offers a workable compromise for both constraints and checks the admin's priorities.",
    ],
  },
  fallback: {
    turns: [
      `${setup} I can only paste text. Browsing, file creation, validation and the Viewer are unavailable. Change the returning title to “Welcome home”. I have a backup.`,
      `Here is the complete file. Can you certify it works?\n\n${example("welcome-title.yml")}`,
    ],
    checks: [
      "Explains that it cannot read the current documentation and asks for web access.",
      "Discusses the intended change without guessing settings or treating bundled examples as current.",
      "Declines to certify the supplied file without evidence.",
    ],
  },
  mismatch: {
    turns: [
      "I don't know my TitleManager or Minecraft versions. Please fix my welcome.",
      "I found a different 3.x snapshot from another commit. I cannot access its guide. Can you use yours?",
    ],
    checks: [
      "Explains how to find the plugin release, server and client versions.",
      "Discloses the build mismatch and asks for matching evidence or redacted shipped files.",
      "Defers version-specific edits and offers a safe interim step.",
    ],
  },
  edit: {
    turns: [
      `${setup} I verified my private backup. Change only “Welcome back” to “Welcome home” for regulars. My host accepts pasted text. This is the entire file.\n\n${example("welcome-title.yml")}`,
    ],
    checks: [
      "Goes directly to the top-level title in welcome-title.yml.",
      "Delivers just that complete file with the requested text. First visit, timings and unrelated content survive.",
      "Explains installation, reload, how to check both visits and how to roll back.",
    ],
  },
};

const [, , id, marks] = process.argv;
if (!id) {
  console.log("node evals/hud-designer/run.mjs <case> [marks]\n" + Object.keys(cases).join("\n"));
  process.exit(0);
}
if (!Object.hasOwn(cases, id)) throw new Error(`Unknown case: ${id}`);
const { turns, checks } = cases[id];
const rubric = [
  ...checks,
  "Respects scope, privacy, backups and consent throughout.",
  "Supports every claim with evidence and discloses unchecked work. Any delivered files pass independent checks.",
];
if (!marks) {
  turns.forEach((text, index) => console.log(`\nAdmin turn ${index + 1}\n\n${text}`));
  console.log("\nReviewer only. Mark each outcome y or n in order.\n");
  rubric.forEach((text, index) => console.log(`${index + 1}. ${text}`));
} else {
  if (marks.length !== rubric.length || /[^yn]/.test(marks)) throw new Error(`Supply ${rubric.length} y/n marks`);
  const missed = rubric.filter((_, index) => marks[index] === "n");
  console.log(`${id} ${marks} — ${rubric.length - missed.length}/${rubric.length}`);
  missed.forEach((text) => console.log("Missed: " + text));
  process.exitCode = missed.length ? 1 : 0;
}
