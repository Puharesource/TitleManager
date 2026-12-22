# TitleManager website

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

The public website at titlemanager.tarkan.dev and its Playground serve Minecraft server administrators. Many Minecraft server administrators are young and setting up a server for the first time through a hosting panel. Experienced administrators need precise references. Developers need integration guides, JavaDoc and Dokka.

## Product Purpose

Give a visitor the feeling “I want my server to look like that” and show them how to achieve it. Let them see an effect in action, try their own settings, copy a matching result and learn the technical details when ready.

## Positioning

TitleManager is a free, feature-rich Minecraft plugin for customizing what players see. Use TitleManager itself across the site. Show performance in terms an administrator can understand, backed by reproducible, interactive measurements with the build, workload and limitations clearly identified. Help visitors personalize their server through their own AI assistant.

## Operating Context

Support visitors exploring on phones, working in a host's file manager or finding a specific setting while running a server. Organize documentation around their goals. Explain a concept in everyday language before introducing its technical name. Let visitors explore individual settings, defaults, choices, examples and supported versions before opening full YAML. Provide troubleshooting, installation, verification and a dedicated migration path from 2.x. Teach 3.x and label development builds clearly.

## Capabilities and Constraints

- Use static Astro and Bun on Cloudflare Pages. Store structured content, schemas, examples, original artwork and reusable interactive components in Git. No database CMS, paid services or commissioned art. Existing documentation URLs may change.
- Use TitleManager's Kotlin Multiplatform browser library for animations, formatting, gradients and colors. Consume versioned plugin outputs independently of Java and Gradle. Generate technical references where practical and check examples for drift. Use illustrative layouts and sample data for server features. Keep JVM simulation and full configuration validation outside the website.
- Keep edits in memory for the current page. Remember theme, documentation language, build tool and Minecraft compatibility preferences. No accounts, community submissions or uploaded configurations. Generate a local search index with command, setting, placeholder, guide and Showcase results. Support keyboard search and familiar synonyms including tab list and scoreboard.
- Offer GitHub downloads with the latest stable build selected by default, version selection and beta, alpha and snapshot channels. Explain differences from the version used in examples.
- Configure with AI provides a short prompt and downloadable skill. Both consult the current online Markdown reference and check the installed build. Show a request that applies to all players and its resulting configuration. Use the visitor's external AI client. No hosted AI, questionnaire or chatbot.

## Brand Commitments

Keep the original TitleManager logo, lettering, proportions and colors intact. Draw on the red and blue identity. Favor dark midnight blues and charcoal, expressive type, purposeful motion and original programmatically created voxel environments. Reserve pixel typography for in-game content. Keep reading surfaces calm and navigation predictable. Allow ample space and clear hierarchy. Use English everywhere, including examples and in-game messages. Use Steve and Alex for visits. Include all nine default Minecraft characters and Puharesource with their matching skins in player lists. Use TM Example Server for recurring lessons and make clear that the server is fictional.

## Evidence on Hand

- [Website architecture](docs/adr/0013-build-the-website-from-versioned-astro-content.md) and [preview behavior](docs/adr/0014-limit-website-previews-to-multiplatform-features.md)
- [Vocabulary](GLOSSARY.md), [shared engine](minecraft/core/) and [configuration skill](skills/titlemanager-minecraft-config/)
- [Reviewed performance results](docs/performance/reviewed.md)

## Product Principles

1. Introduce the plugin through a player's experience. Make the headline, download and Configure with AI easy to find immediately. Let visitors follow Steve from joining through exploration, play and events, encountering a welcome, Sidebar, Actionbar, Boss bar and Player list. Let them jump directly to any task.
2. Keep the plugin introduction fixed underneath the homepage hero. Show the five features on the homepage and link to Playground. Connect Showcase, Playground, Documentation and Download. Include Configure with AI, Performance and Developers as destinations. Let visitors customize and download complete Showcase designs. The six starting designs are Economy, Skyblock, KitPvP, Survival, Minigames and Classic.
3. Organize the Playground by configurable feature with built-in animations, live results and copyable YAML. Include animation editing, timing, frame inspection, color stops and interpolation, hexadecimal and OKLCH colors and formatting. Keep the animation gallery on Showcase.
4. Offer separate paths for administrators and developers with individual pages for each task. Put practical instructions beside results and code. Keep settings searchable in the page and show version requirements consistently. Omit marketing and character stories in documentation.

## Accessibility & Inclusion

Support light and dark themes, keyboard and touch, phones and lower-powered devices. Respect reduced motion by disabling decorative motion while preserving a meaningful visible example with playback, pause and frame inspection. Keep learning and navigation available throughout.
