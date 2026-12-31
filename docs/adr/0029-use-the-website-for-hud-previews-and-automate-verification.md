# Use the website for HUD previews and automate verification

The website will be the single place to preview TitleManager designs interactively. A solo maintainer cannot regularly test separate applications. Sharing layout alone has already allowed their artwork to diverge. For example, the website recognises a heart sprite that the local Viewer draws as a missing texture.

## One renderer for 3.0.0

The website is TitleManager's only supported interactive application outside Minecraft. Consolidate useful controls in the Playground, Showcase and documentation. Retire the downloadable Viewer, the separate animation demo and the dedicated `/hud-preview/` page. Keep example customisation and downloads. Leave uploading, editing and exporting a visitor's full configuration package out of 3.0.0.

Kotlin owns animation timing, Rich text, HUD behaviour, packet simulation and Client state. The website owns visual presentation, including layout, fonts, textures and scenery. Website examples and automated screenshots use the same renderer and asset definitions. Label [sample data](0014-limit-website-previews-to-multiplatform-features.md) clearly. A screenshot alone cannot establish what the plugin sent.

## The default Showcase design

Use the [shipped YAML](0026-version-configuration-independently-of-releases.md) as the source for the default Showcase design. Generate the website example with sample data so local website development still works without a JDK. Check that the generated example matches the shipped files in CI. Use the same design for HUD Designer guidance, screenshot checks, the shipped performance workload and marketplace captures.

## Automated verification

An agent must be able to supply a local configuration and a Scenario, select the player, versions and tick, and render the resulting Client state without opening an interactive application. Produce screenshots, machine-readable Diagnostics and the Packet stream. Keep private configurations local. The public website runs on sample inputs without requiring a simulation server.

This changes the role of the Viewer in [ADR 0001](0001-share-a-simulated-server-between-packet-tests-and-the-viewer.md) and [ADR 0004](0004-share-the-simulated-client-across-jvm-and-browser.md). Retain the simulated server, shared client and independent packet checks. Transfer coverage of replay, rendering and package consumption to automated checks before removing the applications. Keep the [live Paper comparisons](0008-measure-plugin-performance-separately-from-simulated-time.md) separate from simulation.

CI checks browser bundles against current Kotlin sources, verifies bundled textures and compares representative frames with expected Client state. Exercise supported sprites, missing assets and glyph fallbacks. For example, the Health row must use the same heart texture in a website example and in the matching simulated frame. Keep local website development [independent of the JDK](0013-build-the-website-from-versioned-astro-content.md).

When screenshots help reviewers judge a visible change, attach matching before and after frames to the PR's Evidence section. Identify them as simulated and record the revisions, Scenario, player, server and client versions, tick and display settings needed to reproduce them. Use safe sample data. Keep the relevant packet, behaviour and performance results alongside the images.

Preserve useful manual cases as automated tests wherever possible. Retire manual scoring workflows. Reserve the maintainer's in-game session for final review.

Keep the [offline validator](../offline-validation.md) in the plugin JAR for automation, migration and [HUD Designer](0005-share-titlemanager-configuration-guidance-across-ai-clients.md). Document it in the advanced reference. Agents must distinguish offline findings from checks that still require a live server.
