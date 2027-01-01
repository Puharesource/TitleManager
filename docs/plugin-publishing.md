# Publishing TitleManager on plugin sites

Gradle stages the shaded plugin JAR with `preparePluginReleaseJar`. The [Publish workflow](../.github/workflows/publish.yml) distributes the verified GitHub release. Only the [marketplace publisher](../.github/scripts/marketplaces.py) uploads to Hangar, including snapshots. Modrinth, CurseForge and Voxel Shop each have a separate switch for numbered 3.x releases. SpigotMC receives a manual submission package for stable releases. BuiltByBit remains optional under [#572](https://github.com/Puharesource/TitleManager/issues/572).

## Where downloads happen

Publish the verified JAR and checksums to GitHub first. Upload those exact bytes to each marketplace that can host them. Let administrators use the marketplace's own download button. Keep GitHub links for source code and support, and use the versioned GitHub download only when the site cannot host the file. Never replace a failed upload with a link to hide a publishing error.

- Use native file uploads on Modrinth, CurseForge, Voxel Shop and BuiltByBit. Leave the download link out of listing descriptions and release notes.
- On CurseForge keep **License → Project distribution → Don't allow distribution to 3rd party** selected. This disables access via the third-party API. Downloads through that API do not count toward [CurseForge downloads or rewards](https://support.curseforge.com/support/solutions/articles/9000207877-project-distribution-toggle). The owner must be [enrolled in the Rewards Program](https://support.curseforge.com/support/solutions/articles/9000197902) for the project to earn points.
- Hangar hosts the file when it fits the [project upload limit](https://hangar.papermc.io/api/internal/data/validations). The workflow reports the chosen method. Update the limit in [the publisher](../.github/scripts/marketplaces.py) if Hangar changes `project.maxFileSize`.

## Accounts and listings

Sign in with an existing maintainer account first. Check the owner, source link and project ID before creating a listing or granting upload access. Keep the plugin free. Save the project URL and ID when creating a draft.

| Site | Maintainer setup | Release automation |
| --- | --- | --- |
| [Hangar](https://hangar.papermc.io/Puharesource/TitleManager) | Reuse the Puharesource project. Check the LGPL setting against the tagged Apache 2.0 license and review the installation links before launch. | Keep the existing production `HANGAR_PROJECT_ID` and `HANGAR_API_TOKEN`. All channels use the same size check. |
| [SpigotMC](https://www.spigotmc.org/resources/titlemanager.1049/) | Keep resource 1049 and confirm its owner can post an update. | Stable 3.x only. [Prepare the update](#spigotmc-publishing) in Actions and submit it in a signed-in browser. |
| [Modrinth](https://modrinth.com/project/titlemanager/settings) | Reuse TitleManager, project ID `AVDMhFDU`. Keep visibility **Unlisted** until 3.0.0 stable is available. | A personal access token needs [VERSION_CREATE](https://docs.modrinth.com/api/operations/createversion/) for uploads. Add [PROJECT_WRITE](https://docs.modrinth.com/api/operations/modifyproject/) only for listing edits. |
| [CurseForge authors](https://authors.curseforge.com/#/projects/1917511/files) | Reuse **TitleManager by Puharesource**, Bukkit Plugins project `1917511`, for CurseForge and BukkitDev. Keep it unlisted until 3.0.0 stable. [Project 70607](https://www.curseforge.com/minecraft/bukkit-plugins/titlemanager) belongs to another author. | Use the production variable `CURSEFORGE_PROJECT_ID` and secret `CURSEFORGE_TOKEN` for the [Upload API](https://support.curseforge.com/support/solutions/articles/9000197321). |
| [Voxel Shop](https://voxel.shop/product/21181/titlemanager) | Reuse Tarkan's free TitleManager draft, resource `21181`. Keep it private until 3.0.0 stable. | Use the production variable `VOXEL_SHOP_RESOURCE_ID` and secret `VOXEL_SHOP_API_KEY` with **Update products** permission. For [postUpdate](https://voxel.shop/wiki/api), set `beta=1` for alpha and beta releases and keep the full version number. |
| [BuiltByBit](https://github.com/BuiltByBit/api-openapi-spec/blob/HEAD/spec.yaml) | Optional. Defer unless the creator already has Ultimate or invited API access. | Stable only. Confirm version creation access before enabling. |

### Before submitting a project

The Modrinth draft is visible only to project members. Anyone with the exact CDN link can still download the JAR. The verified [3.0.0-alpha.1](https://modrinth.com/plugin/titlemanager/version/BFTQ7faI) upload is for draft setup only. Keep the project out of review until this alpha has been removed from the listing and the intended release is in place. Check the [gallery](https://modrinth.com/plugin/titlemanager/settings/gallery), choose tags, confirm platform support and review the [disclosures](#modrinth-disclosures) before submission. After approval, **Unlisted** allows anyone with the URL to view the project. Changing visibility to **Public** is a separate launch step.

On CurseForge, [preview the project](https://www.curseforge.com/minecraft/bukkit-plugins/titlemanager-by-puharesource/preview) before the first file upload, which starts moderation. Check that the **Unlisted** setting remains enabled through prereleases. After approval, anyone with the link can view the project. Review the public download before turning off **Unlisted** in the General tab at launch.

Voxel Shop required a file to save the private draft. It contains the verified `3.0.0-alpha.1` JAR for draft setup only. The initial upload form offered no Beta selector. Before making the listing public, replace the draft file with the verified stable JAR, update the description and requirements, and confirm the alpha will stay private. Check the version history for duplicates. Keep the price at zero and leave obfuscation and fingerprinting off. Mark only server versions tested on a live server for that build.

1. Check the license at the **release tag**. [PR #592](https://github.com/Puharesource/TitleManager/pull/592) updated the repository and package metadata to Apache 2.0. [The first alpha](https://github.com/Puharesource/TitleManager/blob/v3.0.0-alpha.1/LICENSE.md) predates that change. Review the license and server requirements for that build separately before using it. Avoid applying current release metadata to historical files.
2. Start with the latest eligible numbered 3.x release. Leave snapshots on GitHub and Hangar, and preserve the original 2.x history. Use the same verified GitHub JAR on every destination. Review the description, logo, support claims and migration instructions before requesting moderation.
3. For each publisher, put its ID in a GitHub Actions variable and its token in a protected **production** environment secret. Keep it disabled until the owner, access, preview and moderation status are confirmed. If moderation requires a first file, check for that version before enabling automatic uploads. Compare the public download with the GitHub checksum and investigate any difference before retrying.

### Modrinth disclosures

Modrinth unlocks [disclosure settings](https://modrinth.com/project/titlemanager/settings/disclosures) after the first version upload. Check the [disclosure guidance](https://support.modrinth.com/en/articles/16567675-content-disclosures) against the uploaded build before saving.

Select **AI-generated code** and **AI-generated text**.

> Generative AI helped write a substantial part of TitleManager’s code and the project description. The GIFs show the TitleManager website rendering sample player data in a browser. A script captures the animation frame by frame and FFmpeg combines the frames into GIFs. Fonts and spacing can differ in Minecraft.

The [capture script](../scripts/capture-listings.cjs) records the homepage and [animation gallery](https://titlemanager.tarkan.dev/showcase/#animation-gallery) examples using the website renderer and FFmpeg. Keep the website preview labels in the gallery so viewers know what they are seeing even without opening the disclosure.

Select **Telemetry** with **Opt-out**.

> TitleManager sends anonymous usage statistics to [bStats](https://bstats.org/docs/server-owners) by default. These include server software, player counts and which features are enabled, such as the sidebar and player list. Anyone can view the [aggregate statistics](https://bstats.org/plugin/bukkit/TitleManager/7318). To disable bStats for all plugins, set `enabled: false` in `plugins/bStats/config.yml` and restart the server.

### bStats chart setup

Before rollout, check the [TitleManager dashboard](https://bstats.org/plugin/bukkit/TitleManager/7318) as a maintainer. Keep the existing five custom charts and their history. Register any missing Simple Pie charts with the following IDs.

- `servers_using_welcomes`, `servers_using_background_actionbar`, `servers_using_boss_bars`
- `servers_using_countdowns`, `servers_using_custom_animations`, `servers_using_legacy_config`
- `servers_using_placeholderapi`, `servers_using_vault`
- `text_format` reports `legacy`, `mixed` or `minimessage`. The other charts report `true` or `false`.

Use each chart's own reporting population. Earlier releases lack the new fields. [MetricsTest](../apps/bukkit-plugin/src/test/kotlin/MetricsTest.kt) verifies the custom payloads offline.

## Release ordering and recovery

Push one version tag at a time. Numbered releases share a concurrency group so that only one job decides which stable release is latest. Wait for the run to complete before pushing another tag. A main snapshot uses the commit message. A tag must have a matching nonempty changelog entry before the build. Include upgrade instructions and the [migration guide](https://titlemanager.tarkan.dev/docs/migration/) in the stable notes when applicable.

Publish creates a **new draft** and attaches the assets and checksums, publishes Maven, then makes the GitHub release public. Only a higher stable version becomes latest. Anonymous reads must confirm the channel, release notes, versioned JAR and SHA-256 before any site job runs. Each site retrieves the original public assets and compatibility data from the release tag.

- If the build failed before creating a draft, fix the problem and check the tag and release history before rerunning.
- If a draft exists, stop and inspect its contents and Maven state. The workflow refuses to replace assets, even on a snapshot. Preserve the existing release.
- If GitHub is already public, check the notes, JAR and checksum before retrying only the missing sites. A failure at one site leaves the other jobs running. Check each outcome in the Actions summary.

## Shared release index

After the anonymous JAR and checksum check, the **Refresh the public release index** job reads all GitHub Releases pages. It replaces [releases.json](https://repo.tarkan.dev/releases.json) in the existing Maven bucket. Before enabling publishing, allow anonymous cross-origin GET requests from `https://titlemanager.tarkan.dev` on that public R2 endpoint. The job compares the served bytes with the generated file and checks the browser access header. If propagation delays or missing tags prevent a refresh, inspect the public release and rerun only the failed index job.

The JSON array lists `tag`, `version`, `track`, `publishedAt` (UTC), `downloadUrl` and `notesUrl`. The generator checks the release channel, publication time and exact uploaded JAR. Releases from 3.x onward also need release notes and the matching SHA-256 asset. Drafts, unrecognised tags and incomplete uploads stay out. Entries sort by descending numeric version, then stable, beta, alpha and snapshot. Beta and alpha numbers sort numerically.

Snapshots also have a numeric `sequence`. Both the index and published plugin use the number of commits reachable from the tagged revision, including the revision itself. A descendant on main always has a larger number. Keep the complete history in publication checkouts and preserve the main branch history. Re-running a build does not change the sequence. The installed JAR stores it in `titlemanager-snapshot-sequence.txt`. Local builds without a snapshot release tag and numbered builds leave this resource blank. Older JARs may lack the resource entirely.

Run these checks from a full checkout. They use local fixtures and do not publish anything.

```sh
python3 -B .github/scripts/test_release_index.py
python3 -B .github/scripts/test_publishing.py
TITLEMANAGER_RELEASE_TAG=snapshot-$(git rev-parse --short=7 HEAD) ./gradlew :apps:bukkit-plugin:test --tests '*SnapshotBuildTest'
(cd website && bun install --frozen-lockfile && bun run build && bunx playwright test tests/site.spec.ts tests/discovery.spec.ts -g 'shared index|late release index|release channels|reserves the stable')
```

## Review the marketplace listings

Edit [the shared description](marketplace/listing.md). CI prepares **listing-preview** without credentials. A push to main that changes only the listing files skips Publish and Docs. CI regenerates examples for review without changing the approved media.

Extract the artifact and open **index.html**. Expand **Simulated Showcase** to inspect the shipped settings with sample data. Its image, Packet stream and reproduction instructions stay in the local preview. Use **Show stills** to check the first frame of each animation. The preview uses local files. Review the text, timing and framing of each display at mobile and desktop widths. Check the banner and project logo separately.

The [capture script](../scripts/capture-listings.cjs) steps through the five examples in the [homepage hero](../website/src/pages/index.astro) using a local website build. The website uses the same HUD renderer as local capture and its own [item and player textures](../website/src/lib/minecraft-assets.ts). Each GIF keeps all 100 positions in its eight-second scene. The sky stays at the opening light so the loop restarts smoothly. Append `--moving-sky` to the capture command to include the full daylight changes. These are simulated previews.

| Editor | File |
| --- | --- |
| Modrinth or Hangar | `modrinth.md` or `hangar.md` |
| CurseForge and BukkitDev | `curseforge.html` for the HTML editor or `curseforge.md` for Markdown |
| Voxel Shop | Import `voxel-shop.bbcode.txt` as BBCode |
| SpigotMC or optional BuiltByBit | `spigotmc.bbcode.txt` or `builtbybit.bbcode.txt` |

The local renderer omits images by default. Use the site's image uploader for the reviewed files in `media/`, following the order in the preview. Use `logo.png` as the project icon. If the banner and five GIFs are already hosted together, pass their HTTPS directory to `listings.py` with `--media-url` to embed them. Check the site's own preview before saving. Keep the drafts private or unlisted until launch.

To rebuild the artifact locally, use Node, Bun, Python 3, FFmpeg and [the offline capture prerequisites](../website/README.md#shipped-showcase).

```sh
(cd website && bun install --frozen-lockfile && bun run build && ./node_modules/.bin/playwright install chromium --only-shell)
bun website/verify-showcase.ts build/listing-preview/skyhaven
NODE_PATH="$PWD/website/node_modules" node scripts/capture-listings.cjs build/listing-preview
python3 -B .github/scripts/listings.py build/listing-preview
```

For the four additional Modrinth and CurseForge gallery GIFs, run this after building the website. Upload `enchanting.gif`, `shuffle.gif`, `aurora.gif` and `regen.gif` from `build/modrinth-gallery/media/` after the five homepage examples. Keep the welcome title featured.

```sh
NODE_PATH="$PWD/website/node_modules" node scripts/capture-listings.cjs build/modrinth-gallery --gallery
```

For copy edits alone, run the following from the repository root. Existing captures stay in place. Without a media directory this makes a text-only preview.

```sh
python3 -B .github/scripts/test_listings.py
python3 -B .github/scripts/listings.py build/listing-preview
```

The Minecraft range and platform names come from the same inputs as the release metadata. The tagged `titleManagerPluginJava` property supplies the plugin minimum. Older tags use the toolchain. A change away from the Apache 2.0 license in [LICENSE.md](../LICENSE.md) stops rendering for review. Check declared support separately from any tested-version fields.

## Synchronize descriptions separately

After reviewing the captures, copy the approved banner and five GIFs to [the media directory](marketplace/media/) and review their diff in the PR. The **Marketplace listings** workflow runs on main for listing or compatibility changes. You can also run it manually on main. Download **listings** for the ready-to-paste files with image links pinned to the last commit that changed the media. Check the rendered previews before applying manual edits on CurseForge, Voxel Shop, SpigotMC and optional BuiltByBit.

Automated edits replace the entire description. Compare the preview with the existing listing before enabling a site. Both switches default to off and require the repository publishing switch. Neither changes project visibility, license settings, gallery or published versions.

| Site | Production variable set to `true` | Additional permission on the existing token |
| --- | --- | --- |
| Modrinth | `ENABLE_MODRINTH_LISTING_SYNC` | [PROJECT_WRITE](https://docs.modrinth.com/api/operations/modifyproject/) |
| Hangar | `ENABLE_HANGAR_LISTING_SYNC` | [edit_page](https://hangar.papermc.io/api-docs) |

A retry reads the current description and skips identical content. When a listing edit fails, correct the source or permission and rerun **Marketplace listings** on main. Keep manual edits reflected in the shared source so the next sync preserves them.

## Automatic marketplace uploads

Set the repository switch `ENABLE_PUBLISHING` and the selected site’s **production** switch to `true`. Modrinth, CurseForge and Voxel Shop start disabled. Hangar preserves existing automatic publishing when its switch is unset. Set it to `false` to pause Hangar. A disabled site skips automatically and needs no credentials. Keep a site disabled until the owner has reviewed its draft, license, visibility and existing files. Uploading a file can start moderation. The workflow never changes project visibility or edits the listing.

| Destination | Production switch | Production ID variable | Production secret |
| --- | --- | --- | --- |
| Hangar | `ENABLE_HANGAR_PUBLISHING` | `HANGAR_PROJECT_ID` | `HANGAR_API_TOKEN` |
| Modrinth | `ENABLE_MODRINTH_PUBLISHING` | `MODRINTH_PROJECT_ID` | `MODRINTH_TOKEN` |
| CurseForge and BukkitDev | `ENABLE_CURSEFORGE_PUBLISHING` | `CURSEFORGE_PROJECT_ID` | `CURSEFORGE_TOKEN` |
| Voxel Shop | `ENABLE_VOXEL_SHOP_PUBLISHING` | `VOXEL_SHOP_RESOURCE_ID` | `VOXEL_SHOP_API_KEY` |

A public `v3.x.y-alpha.N`, `v3.x.y-beta.N` or `v3.x.y` release starts independent jobs. Each checks the GitHub release channel, public notes, filename and SHA-256 before contacting the marketplace. The job summary shows the checksum, omitted Minecraft versions and outcome. A failed job leaves the other destinations running.

- Hangar requires `create_version` and accepts snapshots as well. The publisher checks the Paper version catalog and compares existing uploads by SHA-256 or exact versioned URL and channel. It verifies the returned version after submission.
- Modrinth and CurseForge receive Markdown notes and the original Alpha, Beta or Release channel. For 3.0.0, use the [verified Paper rows](../skills/titlemanager-minecraft-config/references/configuration.md#minecraft-compatibility) with standard startup for flat version catalogs, limited to the tagged Gradle range and the site’s catalog. List the tested Spigot and Paper JVM combinations separately in the description. Review [the live evidence](compatibility-885.md) before updating the rows. An empty intersection stops that site.
- Voxel Shop receives BBCode. An alpha keeps its full version number and uses Beta, as does a beta. Stable releases omit the beta flag. [postUpdate](https://voxel.shop/wiki/api) has no game version field. Check supported versions in the listing separately. Keep the switch off until the site approves the resource and the initial draft file has been handled. Its API can reject history checks for unapproved drafts. The workflow excludes `3.0.0-alpha.1` on this site.
- Check **Files** in the CurseForge author dashboard before the first upload. Its [author API](https://support.curseforge.com/support/solutions/articles/9000197321) cannot confirm uploads made outside this workflow. Avoid uploading the same version manually. A returned file ID confirms submission and moderation can still be pending.

### Preview without publishing

CI runs simulated uploads and saves **marketplace-preview** with each site's release metadata. To preview locally, use an entry that exists in the working copy of [CHANGELOG.md](../CHANGELOG.md). The preview uses local version names and resolves no live catalog IDs. Pass the built JAR path as a final argument to preview the Hangar size decision and checksum. CI uses the snapshot JAR for this check only. It needs no credentials.

```sh
python3 -B .github/scripts/test_publishing.py
python3 -B .github/scripts/test_marketplaces.py
./gradlew preparePluginReleaseJar
python3 -B .github/scripts/marketplaces.py --preview v3.0.0 build/marketplace-preview build/release-assets/TitleManager-3.0.0-SNAPSHOT.jar
```

### Onboard or retry one destination

1. Check the original GitHub release and the target site's version history. For a first upload choose the latest eligible 3.x tag. Check the tagged server requirements and license and make sure no manual copy exists.
2. Enable the selected site's production switch. Open **Actions → Publish → Run workflow** on **main**, choose **retry-marketplace**, select **destination** and enter the public tag in **marketplace_tag**. For a Hangar snapshot use the original `snapshot-<seven-character-sha>` tag. This action can upload immediately. It skips compilation, Maven, GitHub release edits, SpigotMC and all other marketplaces.
3. Review the run summary and author dashboard. After moderation compare the downloaded JAR against GitHub's SHA-256. A successful upload leaves project launch and listing edits with the maintainer.

Modrinth retries compare the version number, channel and primary file's SHA-512. CurseForge and Voxel Shop use [GitHub deployment records](https://docs.github.com/en/rest/deployments/deployments) with task `titlemanager-<destination>-<tag>`. A record stores the project ID and original SHA-256. Its success status stores the returned file or update ID. Voxel Shop also checks the update history and beta flag. Allow time for the site's history cache to refresh.

A rejected upload can be retried after correcting the cause. An interrupted or uncertain submission blocks replay. Check the destination and pending moderation queue first. For an unfinished record, a maintainer can [record a deployment status](https://docs.github.com/en/rest/deployments/statuses#create-a-deployment-status) after verifying the outcome. Use `success` with the numeric file or update ID as the description only for a matching download. Use `failure` only after confirming the file was never accepted. Set `auto_inactive` to `false`. Leave unresolved conflicts blocked.

## SpigotMC publishing

GitHub Actions only reads the public GitHub release and tagged listing inputs to prepare this package. The job needs no SpigotMC credentials or production environment access. A maintainer signs in to SpigotMC to check the version history, upload the JAR and publish the update.

For a new tag, add a matching `## 3.x.y` entry in [CHANGELOG.md](../CHANGELOG.md). Include the exact suffix for an alpha or beta. Cover changes since the previous numbered release for prereleases and since the previous stable release for stable versions. Preserve earlier entries. Missing, duplicate or empty entries stop tagged publication.

Preview locally from the repository root with the version you are preparing. This example uses the 3.0.0 entry and makes no network requests.

```sh
python3 -B .github/scripts/spigot.py v3.0.0 build/spigot-preview --preview
```

With `ENABLE_PUBLISHING` enabled, publishing a stable 3.x tag prepares an update after GitHub makes the release public. The job downloads the versioned JAR anonymously and checks its SHA-256 against the matching checksum file. It uses the public release notes and the shared description, Minecraft range, plugin toolchain and license from the release tag.

1. Open the **Publish** run summary. Download and extract **spigot-manual-update** for the verified JAR, editable BBCode description, version, title, update body, fallback link and checklist. The offline preview contains only text.
2. Check [resource 1049](https://www.spigotmc.org/resources/titlemanager.1049/) for an existing or newer version. If one exists, stop. Review the listing description and compatibility fields separately. Open **Post Resource Update** and check the previous version shown in **Version String**.
3. Choose **Uploaded file → Upload Your Resource** for the extracted JAR. Use **Direct download URL** only if the JAR exceeds the site's limit. Enter **Version String** and **Update Title**, then choose **Use BB Code Editor** and paste the update body. Check **Preview** and the attachment before clicking **Save Update**.
4. Download the posted file and compare its SHA-256 with the summary. On macOS, use `shasum -a 256 TitleManager-3.0.0.jar` with the actual filename.

To regenerate the package, select **Actions → Publish → Run workflow** on **main**, choose **prepare-spigot** and enter the existing stable tag in **spigot_tag**. This skips the build, GitHub release edits, Maven and Hangar. If the public release, notes, listing inputs or verified download are unavailable, investigate the original release. Never use **publish** to retry the handoff.
