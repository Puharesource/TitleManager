import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    `java-platform`
    `maven-publish`
    kotlin("multiplatform") version "2.5.0" apply false
    kotlin("jvm") version "2.5.0" apply false
    kotlin("plugin.serialization") version "2.5.0" apply false
    id("org.jetbrains.kotlinx.kover") version "0.9.11" apply false
    id("org.jetbrains.dokka") version "2.3.1" apply false
    id("org.jetbrains.dokka-javadoc") version "2.3.1" apply false
    id("org.sonarqube") version "7.6.0.18749"
}

group = "dev.tarkan.titlemanager"
version = providers.gradleProperty("titleManagerCoreVersion").get()

sonar {
    properties {
        property("sonar.projectKey", "tarkan_titlemanager")
        property("sonar.organization", "tarkan")
        property("sonar.host.url", "https://sonarcloud.io")
    }
}

repositories {
    mavenCentral()
}

val publicModules = setOf(
    ":engine",
    ":engine:animation",
    ":engine:color",
    ":engine:placeholder",
    ":engine:playback",
    ":engine:text",
    ":minecraft:expressions",
    ":minecraft:time",
    ":minecraft:formatting",
    ":minecraft:platform",
    ":minecraft:sidebar",
    ":minecraft:storage",
    ":minecraft:authoring",
    ":minecraft:yaml",
    ":minecraft:json",
    ":minecraft:core",
    ":platforms:bukkit:api",
    ":platforms:bukkit:titles",
    ":testing:platform-conformance",
)

subprojects {
    pluginManager.withPlugin("maven-publish") {
        check(path in publicModules) { "Review publication of $path before adding it to publicModules" }
        @OptIn(ExperimentalAbiValidation::class)
        extensions.configure<KotlinProjectExtension> {
            abiValidation {
                filters.exclude {
                    byNames.add("dev.tarkan.titlemanager.**.internal.**")
                    annotatedWith.add("dev.tarkan.titlemanager.ExperimentalTitleManagerApi")
                }
            }
        }
    }

    tasks.withType<Test>().configureEach {
        failOnNoDiscoveredTests = false
    }
}

val npmCommand = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) "npm.cmd" else "npm"
val titleManagerSupportedMinecraftVersions = providers.gradleProperty("titleManagerSupportedMinecraftVersions")
val titleManagerPaperApiVersion = providers.gradleProperty("titleManagerPaperApiVersion")

val validateSupportedMinecraftVersions = tasks.register("validateSupportedMinecraftVersions") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Validate marketplace Minecraft version metadata covers the configured Paper API version."
    val supportedVersions = titleManagerSupportedMinecraftVersions
    val paperApiVersion = titleManagerPaperApiVersion
    inputs.property("titleManagerSupportedMinecraftVersions", supportedVersions)
    inputs.property("titleManagerPaperApiVersion", paperApiVersion)

    doLast {
        val latestSupportedVersion = supportedVersions.get()
            .substringAfterLast('-')
            .substringBefore('x')
            .trimEnd('.')
        val configuredPaperVersion = paperApiVersion.get().substringBefore(".build.").substringBefore("-R")

        check(configuredPaperVersion == latestSupportedVersion || configuredPaperVersion.startsWith("$latestSupportedVersion.")) {
            "titleManagerSupportedMinecraftVersions=${supportedVersions.get()} does not cover titleManagerPaperApiVersion=${paperApiVersion.get()}"
        }
    }
}

val checkArchitecture = tasks.register<Exec>("checkArchitecture") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Check production dependencies, package ownership and published JVM signatures."
    commandLine("python3", "scripts/contracts/architecture.py")
    subprojects.filter { it.buildFile.isFile }.forEach { module ->
        val dependencies = module.configurations
            .filterNot { it.name.contains("test", ignoreCase = true) }
            .flatMap { it.dependencies.withType<ProjectDependency>() }
            .map { it.path }
            .toSortedSet()
        check(module.projectDir == file(module.path.drop(1).replace(':', '/'))) {
            "Update the architecture source roots for ${module.path}"
        }
        args("--module", module.path)
        args(dependencies)
        if (module.path in publicModules) {
            val jar = if (module.pluginManager.hasPlugin("org.jetbrains.kotlin.multiplatform")) "jvmJar" else "jar"
            val artifact = module.tasks.named<Jar>(jar).flatMap { it.archiveFile }
            dependsOn(artifact)
            args("--public", module.path, artifact.get().asFile)
        }
    }
}

publishing {
    repositories {
        maven {
            name = "titleManagerLocal"
            url = layout.buildDirectory.dir("titlemanager-local-maven").get().asFile.toURI()
        }
    }
    publications {
        create<MavenPublication>("bom") {
            from(components["javaPlatform"])
            artifactId = "titlemanager-bom"
            pom {
                name.set("TitleManager BOM")
                description.set("Coordinated versions of the public TitleManager libraries.")
                url.set("https://titlemanager.tarkan.dev")
            }
        }
    }
}

// Read the final artifact IDs, including JVM-only libraries with custom Maven names.
gradle.projectsEvaluated {
    publicModules.forEach { path ->
        val publications = project(path).extensions.getByType<PublishingExtension>().publications
        publications.withType<MavenPublication>().forEach { publication ->
            if (publication.name != "macosArm64") {
                dependencies.constraints.add("api", "$group:${publication.artifactId}:$version")
            }
        }
    }
}

val publicMavenRepositoryDirectory = layout.buildDirectory.dir("maven-repository")

// A local Maven repository retains every timestamped SNAPSHOT. Stage only this build.
val publishers = listOf(rootProject) + publicModules.map(::project)
val resetPublicationStaging = tasks.register<Delete>("resetPublicationStaging") {
    delete(publishers.map { it.layout.buildDirectory.dir("titlemanager-local-maven") })
}
publishers.forEach { module ->
    module.tasks.withType<PublishToMavenRepository>().configureEach {
        mustRunAfter(resetPublicationStaging)
    }
}

val syncPublicMavenRepository = tasks.register<Sync>("syncPublicMavenRepository") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Collect public Maven publications for repo.tarkan.dev."
    check(!providers.gradleProperty("verifyMacosArm64").isPresent) { "Use the presentation repository for native verification" }
    check(publicModules.all { project(it).version == version }) { "Public modules must share the BOM version $version" }
    into(publicMavenRepositoryDirectory)
    dependsOn(resetPublicationStaging)
    publishers.forEach { module ->
        dependsOn(module.tasks.named("publishAllPublicationsToTitleManagerLocalRepository"))
        from(module.layout.buildDirectory.dir("titlemanager-local-maven"))
    }
}

tasks.register<Zip>("bundlePublicMavenRepository") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Bundle public Maven publications for GitHub Release assets."
    dependsOn(syncPublicMavenRepository)
    archiveFileName.set("titlemanager-maven-repository-${project.version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    from(publicMavenRepositoryDirectory)
}

tasks.register<Zip>("bundleBrowserPackages") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Bundle installable ES modules with TypeScript declarations."
    archiveFileName.set("titlemanager-browser-${project.version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    publicModules.map(::project).forEach { module ->
        val distribution = module.tasks.findByName("jsNodeProductionLibraryDistribution") ?: return@forEach
        into("@titlemanager/${module.name}") {
            from(distribution)
        }
    }
}

tasks.register<Zip>("bundleApiReferenceDocs") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Bundle generated JavaDoc and Dokka API reference docs for GitHub Release assets."
    dependsOn("syncApiReferenceDocs")
    archiveFileName.set("titlemanager-api-reference-${project.version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    from(layout.buildDirectory.dir("docs/api"))
}

tasks.register<Zip>("bundleDocsSite") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Bundle the Astro website for GitHub Release assets."
    dependsOn("buildDocsSite")
    archiveFileName.set("titlemanager-docs-site-${project.version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    from(layout.buildDirectory.dir("pages"))
    // File servers and extracted release archives cannot interpret Cloudflare redirects.
    from(layout.buildDirectory.dir("docs/aliases"))
}

tasks.register<Copy>("preparePluginReleaseJar") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Copy the shaded plugin jar to the release asset name."
    dependsOn(":apps:bukkit-plugin:shadowJar")
    val pluginVersion = providers.gradleProperty("titleManagerJvmVersion")
    from(project(":apps:bukkit-plugin").layout.buildDirectory.file("libs/bukkit-plugin-${pluginVersion.get()}-all.jar"))
    into(layout.buildDirectory.dir("release-assets"))
    rename { "TitleManager-${pluginVersion.get()}.jar" }
}

val prepareHudDesigner = tasks.register<Sync>("prepareHudDesigner") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Stage the installable skill and chat downloads served by the release docs."
    dependsOn("buildDocsSite")
    from(layout.buildDirectory.dir("pages/hud-designer")) {
        include(
            "titlemanager-minecraft-config.zip",
            "titlemanager-hud-prompt.txt",
            "titlemanager-hud-browse.txt",
            "titlemanager-hud-reference.md",
        )
    }
    into(layout.buildDirectory.dir("release-assets/hud-designer"))
}

tasks.register("prepareReleaseAssets") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Prepare release assets for GitHub, Hangar, and optional Spigot publishing."
    dependsOn(prepareHudDesigner, "preparePluginReleaseJar", "bundlePublicMavenRepository", "bundleBrowserPackages", "bundleApiReferenceDocs", "bundleDocsSite")
}

val installWebViewer = tasks.register<Exec>("installWebViewer") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Install the TitleManager web viewer npm dependencies."
    workingDir = layout.projectDirectory.dir("apps/web-viewer").asFile
    commandLine(npmCommand, "ci", "--quiet")

    inputs.files(
        layout.projectDirectory.file("apps/web-viewer/package.json"),
        layout.projectDirectory.file("apps/web-viewer/package-lock.json"),
    )
    outputs.dir(layout.projectDirectory.dir("apps/web-viewer/node_modules"))
}

val copyWebViewerCore = tasks.register<Exec>("copyWebViewerCore") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Copy the generated Kotlin/JS core package into the web viewer workspace."
    dependsOn(":minecraft:core:jsNodeProductionLibraryDistribution")
    workingDir = layout.projectDirectory.dir("apps/web-viewer").asFile
    commandLine("node", "scripts/copy-core.mjs")

    inputs.dir(layout.projectDirectory.dir("minecraft/core/build/dist/js/productionLibrary"))
    outputs.dir(layout.projectDirectory.dir("apps/web-viewer/.generated/titlemanager-core"))
}

val buildWebViewer = tasks.register<Exec>("buildWebViewer") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Build the TitleManager web viewer against the generated shared core package."
    dependsOn(installWebViewer, copyWebViewerCore)
    workingDir = layout.projectDirectory.dir("apps/web-viewer").asFile
    commandLine(npmCommand, "run", "build:no-prepare", "--", "--emptyOutDir")

    inputs.files(fileTree("apps/web-viewer/src"), "apps/web-viewer/index.html", "apps/web-viewer/tsconfig.json", "apps/web-viewer/vite.config.ts")
    inputs.dir(layout.projectDirectory.dir("apps/web-viewer/.generated/titlemanager-core"))
    outputs.dir(layout.projectDirectory.dir("apps/web-viewer/dist"))
}

val website = layout.projectDirectory.dir("website")
val installDocsSite = tasks.register<Exec>("installDocsSite") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Install the locked Astro website dependencies."
    workingDir = website.asFile
    commandLine("bun", "install", "--frozen-lockfile")
    inputs.files(website.file("package.json"), website.file("bun.lock"), website.dir("vendor"))
    outputs.file(website.file("node_modules/.bin/astro"))
}

tasks.register("copyDocsSiteCore") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Prepare the browser libraries used by the Astro site and animation previews."
    dependsOn("bundleBrowserPackages", ":testing:hud-client:compileProductionExecutableKotlinJs")
}

val syncApiReferenceDocs = tasks.register<Sync>("syncApiReferenceDocs") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Generate and copy JavaDoc and Dokka Kotlin API reference docs for the website and release archives."
    dependsOn(
        ":engine:animation:dokkaGeneratePublicationHtml",
        ":engine:color:dokkaGeneratePublicationHtml",
        ":minecraft:formatting:dokkaGeneratePublicationHtml",
        ":engine:text:dokkaGeneratePublicationHtml",
        ":engine:placeholder:dokkaGeneratePublicationHtml",
        ":engine:playback:dokkaGeneratePublicationHtml",
        ":minecraft:expressions:dokkaGeneratePublicationHtml",
        ":minecraft:platform:dokkaGeneratePublicationHtml",
        ":minecraft:sidebar:dokkaGeneratePublicationHtml",
        ":testing:platform-conformance:dokkaGeneratePublicationHtml",
        ":minecraft:core:dokkaGeneratePublicationHtml",
        ":platforms:bukkit:api:dokkaGeneratePublicationHtml",
        ":platforms:bukkit:api:dokkaGeneratePublicationJavadoc",
    )

    into(layout.buildDirectory.dir("docs/api"))
    into("kotlin") {
        from(layout.projectDirectory.dir("platforms/bukkit/api/build/dokka/html"))
    }
    into("kotlin/engine-animation") {
        from(layout.projectDirectory.dir("engine/animation/build/dokka/html"))
    }
    into("kotlin/engine-placeholder") {
        from(layout.projectDirectory.dir("engine/placeholder/build/dokka/html"))
    }
    into("kotlin/engine-playback") {
        from(layout.projectDirectory.dir("engine/playback/build/dokka/html"))
    }
    into("kotlin/minecraft-formatting") {
        from(layout.projectDirectory.dir("minecraft/formatting/build/dokka/html"))
    }
    into("kotlin/engine-text") {
        from(layout.projectDirectory.dir("engine/text/build/dokka/html"))
    }
    into("kotlin/engine-color") {
        from(layout.projectDirectory.dir("engine/color/build/dokka/html"))
    }
    into("kotlin/minecraft-expressions") {
        from(layout.projectDirectory.dir("minecraft/expressions/build/dokka/html"))
    }
    into("kotlin/minecraft-platform") {
        from(layout.projectDirectory.dir("minecraft/platform/build/dokka/html"))
    }
    into("kotlin/minecraft-sidebar") {
        from(layout.projectDirectory.dir("minecraft/sidebar/build/dokka/html"))
    }
    into("kotlin/platform-conformance") {
        from(layout.projectDirectory.dir("testing/platform-conformance/build/dokka/html"))
    }
    into("kotlin/titlemanager-core") {
        from(layout.projectDirectory.dir("minecraft/core/build/dokka/html"))
    }
    into("javadoc") {
        from(layout.projectDirectory.dir("platforms/bukkit/api/build/dokka/javadoc"))
    }
}

val buildDocsSite = tasks.register<Exec>("buildDocsSite") {
    group = LifecycleBasePlugin.BUILD_GROUP
    description = "Build and verify the Astro site, Viewer, plugin manual and release downloads."
    dependsOn(installDocsSite, "copyDocsSiteCore", syncApiReferenceDocs, "preparePluginReleaseJar")
    dependsOn(":testing:hud-simulation:prepareHudPreview")
    workingDir = website.asFile
    commandLine("bun", "run", "build:release")

    val hudVersion = providers.gradleProperty("titleManagerJvmVersion").get()
    environment("TITLEMANAGER_SITE_BUILD", "1")
    environment("TITLEMANAGER_JVM_VERSION", hudVersion)
    environment("TITLEMANAGER_CORE_VERSION", project.version.toString())
    inputs.property("hudVersion", hudVersion)
    inputs.property("coreVersion", project.version.toString())
    inputs.property("hudReleaseTag", providers.environmentVariable("TITLEMANAGER_RELEASE_TAG").orElse(""))
    inputs.files(
        fileTree(website) {
            exclude("node_modules/**", "dist/**", ".astro/**", "test-results/**", "src/generated/**")
            exclude("public/api/**", "public/hud-preview/**", "public/builds/**", "public/examples/**", "public/hud-designer/**")
            exclude("public/Minecraft-font-LICENSE.txt", "public/titlemanager-minecraft-config.zip", "public/configuration.md")
            exclude("snippets/build/**", "snippets/.gradle/**", "snippets/.kotlin/**")
        },
    )
    inputs.files("gradle.properties", "docs/performance/reviewed.md")
    inputs.dir("skills/titlemanager-minecraft-config")
    inputs.dir("apps/bukkit-plugin/src/main/resources")
    inputs.dir("testing/hud-client/src/jsMain/resources")
    inputs.dir("testing/hud-client/build/compileSync/js/main/productionExecutable/kotlin")
    inputs.dir(layout.buildDirectory.dir("docs/api"))
    inputs.dir(layout.buildDirectory.dir("docs/hud-preview"))
    inputs.file(layout.buildDirectory.file("release-assets/TitleManager-$hudVersion.jar"))
    inputs.file(layout.buildDirectory.file("distributions/titlemanager-browser-${project.version}.zip"))
    outputs.dir(layout.buildDirectory.dir("pages"))
    outputs.dir(layout.buildDirectory.dir("docs/aliases"))
    outputs.dir(website.dir("dist"))
    outputs.file(website.file("src/generated/hud-chat.json"))
}

val auditWebViewer = tasks.register<Exec>("auditWebViewer") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Audit production dependencies for the TitleManager web viewer."
    dependsOn(installWebViewer)
    workingDir = layout.projectDirectory.dir("apps/web-viewer").asFile
    commandLine(npmCommand, "audit", "--omit=dev", "--audit-level=moderate")
}

val checkWebViewer = tasks.register("checkWebViewer") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Build and audit the TitleManager web viewer."
    dependsOn(buildWebViewer, auditWebViewer)
}

tasks.named("check") {
    dependsOn(checkArchitecture)
    dependsOn(publicModules.map { "$it:checkKotlinAbi" })
    dependsOn(validateSupportedMinecraftVersions)
    dependsOn(checkWebViewer, buildDocsSite)
}

tasks.register<Exec>("loadTest") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Run an explicit load profile against isolated Paper through Aspire."
    val pluginJar = project(":apps:bukkit-plugin").tasks.named<Jar>("shadowJar").flatMap { it.archiveFile }
    dependsOn(pluginJar, ":testing:load-test:installDist")
    workingDir("testing/load-test")
    val accepted = providers.gradleProperty("acceptMinecraftEula")
    val profile = providers.gradleProperty("loadTestProfile")
    val players = providers.gradleProperty("loadTestPlayers")
    val cycles = providers.gradleProperty("loadTestCycles")
    val jfr = providers.gradleProperty("loadTestJfr")
    val config = providers.gradleProperty("loadTestConfig").map { file(it).absolutePath }
    val jdk = project(":apps:bukkit-plugin").extensions.getByType<JavaToolchainService>().launcherFor {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    doFirst {
        val home = jdk.get().metadata.installationPath.asFile
        environment("JAVA_HOME", home)
        environment("PATH", "$home/bin" + File.pathSeparator + System.getenv("PATH"))
        environment("LOAD_TEST_PROFILE", profile.getOrElse(""))
        environment("LOAD_TEST_PLAYERS", players.getOrElse(""))
        environment("LOAD_TEST_CYCLES", cycles.getOrElse(""))
        environment("LOAD_TEST_JFR", jfr.getOrElse("false"))
        accepted.orNull?.let { environment("ACCEPT_MINECRAFT_EULA", it) }
        commandLine("python3", "-u", "run.py", pluginJar.get().asFile)
        config.orNull?.let { args(it) }
    }
}
