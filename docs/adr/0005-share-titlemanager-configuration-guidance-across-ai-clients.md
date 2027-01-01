# Share TitleManager configuration guidance across AI clients

Maintain one source of configuration guidance for the `titlemanager-minecraft-config` agent skill, downloadable skill archive and chat prompts. Separate guides would let fixes to configuration rules reach some server admins and miss others.

Publish the skill alongside each TitleManager release. Generate technical references from the plugin where possible and check them for drift in CI. Keep design principles, interview guidance and troubleshooting workflows handwritten. The assistant recognises 2.x configurations to help admins migrate and produces 3.x files only.

## Consequences

The installed skill and short prompt use the [online Markdown index](https://titlemanager.tarkan.dev/ai/docs.md). The skill describes the workflow and loads the relevant rules, examples and compatibility tables on demand. This supersedes the original offline prompt. Match references to the installed TitleManager version. Admins may be running an older release than the one the assistant knows.

A chat can return a complete configuration for a fresh installation or just the affected files for an existing one. An agent with file access can back up and edit relevant files, preserving unrelated settings. For 2.x upgrades, let the plugin migrate first. Installing a complete 3.x configuration up front can cause the migrator to skip the admin's settings.

Server files and logs can contain credentials and player data. Limit discovery to relevant files, ask admins to redact sensitive details and obtain explicit permission before interacting with a running server or sending configuration to an external service.

The assistant can propose a HUD design using a text mockup. Use [website previews and automated rendering](0029-use-the-website-for-hud-previews-and-automate-verification.md) for visual examples. The [offline validator](../offline-validation.md) reuses the plugin's parser and validation rules so a second implementation cannot drift from the plugin. Its human-readable and machine-readable results distinguish errors, warnings and checks that need a running server. The assistant must say which checks it actually performed.

Check generated references, examples and distribution artifacts in CI. Keep evaluations that run an AI model separate so routine builds do not depend on paid services.
