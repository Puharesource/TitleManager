# Limit website previews to multiplatform features

Use TitleManager's shared Kotlin Multiplatform code for live website examples such as animations, colors and [gradients](0006-choose-gradient-interpolation-independently-of-color-notation.md). This keeps the examples faithful to the plugin while letting visitors experiment privately in their browsers. A dependency on the JVM [simulated server](0001-share-a-simulated-server-between-packet-tests-and-the-viewer.md) would tie simple lessons to a full server simulation.

## Consequences

Use the same controls and preview behavior for lessons, Showcase designs and the Playground. A copied example must reproduce the visitor's choices. Identify sample values and explain which parts of a design require a running server to verify.

Illustrate server-dependent features with sample HUD layouts. For example, a visitor can toggle Sidebar rows and edit a heading. The shared engine renders the heading's gradient, while the website supplies the example player count and positions the rows. The preview makes no claim to have resolved a live placeholder or verified server behavior.

Keep edits and saved drafts in the browser. Leave whole-configuration validation and Scenario execution to the existing local tools. Do not duplicate JVM behavior in website code or plan a port as part of the website rewrite.

Reduced motion must preserve the example. Show a meaningful frame, let visitors play and pause the animation and make individual frames available for inspection.
