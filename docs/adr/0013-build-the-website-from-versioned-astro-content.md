# Build the website from versioned Astro content

Build a static Astro site from structured content and reusable interactive components in the TitleManager repository. Contributors and AI agents need to read, change and review the whole site from a checkout. We considered EmDash for visual editing, but keeping its database in sync with Git would add a second authoring workflow without a need for independent publishing.

## Consequences

Keep pages, content schemas, examples, original artwork and components under version control. Build the search index from the published content and run searches in the browser.

Use Bun to install dependencies, run the development server, test and build the site. Contributors must be able to work on the website without installing a JDK or running Gradle. The plugin build produces a versioned Kotlin/JS package and generates technical references from authoritative plugin data where practical. The website consumes those outputs independently, including JavaDoc and Dokka.

Default downloads to GitHub's latest stable release, even when the website demonstrates features from a newer development build. Let administrators pick a version from the stable, beta, alpha and snapshot channels. Explain when the selected version differs from the 3.x examples, match technical references and [AI configuration guidance](0005-share-titlemanager-configuration-guidance-across-ai-clients.md) to the installed build and give administrators upgrading from 2.x a separate migration path.

The project has no budget for paid services or commissioned artwork. Keep AI assistance in the visitor's own client. The website can supply versioned guidance and examples without running a model or sending a visitor's configuration to an AI service.
