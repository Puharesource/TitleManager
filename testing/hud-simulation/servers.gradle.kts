// Both runViewer and the released launcher provision matching server classes locally.
repositories {
    mavenCentral()
    // These server snapshots have unpublished parent POMs. Only their jars are needed.
    exclusiveContent {
        forRepository { maven("https://repo.codemc.io/repository/nms/") { metadataSources { artifact() } } }
        filter { includeVersion("org.spigotmc", "spigot", "1.16.5-R0.1-SNAPSHOT") }
    }
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.elmakers.com/repository/") {
        content {
            includeVersion("org.spigotmc", "spigot", "1.16.3-R0.1-SNAPSHOT")
            includeVersion("org.spigotmc", "spigot", "1.17.1-R0.1-SNAPSHOT")
        }
        metadataSources { artifact() }
    }
    maven("https://maven.elmakers.com/repository/") {
        content {
            includeModule("org.spigotmc", "spigot")
            // A standalone Viewer has no cached parent from the legacy adapter builds.
            includeModule("org.spigotmc", "spigot-parent")
        }
    }
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://jitpack.io") {
        content { includeModule("com.github.MilkBowl", "VaultAPI") }
    }
    maven("https://repo.extendedclip.com/releases/")
}

val spigotRevisions = mapOf(
    "1.8" to "v1_8_R1",
    "1.8.3" to "v1_8_R2",
    "1.8.8" to "v1_8_R3",
    "1.9" to "v1_9_R1",
    "1.9.4" to "v1_9_R2",
    "1.10.2" to "v1_10_R1",
    "1.11.2" to "v1_11_R1",
    "1.12.2" to "v1_12_R1",
    "1.13" to "v1_13_R1",
    "1.13.2" to "v1_13_R2",
    "1.14.4" to "v1_14_R1",
    "1.15.2" to "v1_15_R1",
    "1.16.1" to "v1_16_R1",
    "1.16.3" to "v1_16_R2",
    "1.16.5" to "v1_16_R3",
)
val sidebarServers = (spigotRevisions.keys + "1.17.1").associateWith { version ->
    configurations.create("sidebar$version") { isTransitive = false }.also {
        dependencies.add(it.name, "org.spigotmc:spigot:$version-R0.1-SNAPSHOT")
    }
}

// The full server jars also bundle incompatible Bukkit, Guava, Gson and Netty classes.
val legacyPackets = tasks.register<Jar>("legacyPackets") {
    inputs.file("servers.gradle.kts")
    archiveClassifier.set("legacy-packets")
    spigotRevisions.forEach { (version, revision) ->
        from(provider { zipTree(sidebarServers.getValue(version).singleFile) }) {
            include("net/minecraft/server/$revision/**")
            include("org/bukkit/craftbukkit/$revision/boss/**", "org/bukkit/craftbukkit/$revision/util/CraftChatMessage*.class")
            if (version == "1.8") include("org/bukkit/craftbukkit/libs/com/google/gson/**")
            if (version == "1.8.8") include("com/mojang/authlib/**")
            if (version == "1.16.1") {
                include(
                    "org/bukkit/craftbukkit/libs/it/unimi/dsi/fastutil/**",
                    "org/bukkit/craftbukkit/libs/org/apache/commons/lang3/**",
                    "com/mojang/datafixers/**",
                    "com/mojang/serialization/**",
                )
            }
            exclude("**/EntityPlayer.class", "**/PlayerConnection.class")
        }
    }
}

val paperJson = configurations.create("paperJson")
val paper = configurations.create("paper")

dependencies {
    paperJson(project(path = ":testing:hud-paper-json", configuration = "server"))
    paper(project(path = ":testing:hud-paper", configuration = "server"))
}

extra["spigotRevisions"] = spigotRevisions
extra["sidebarServers"] = sidebarServers

tasks.withType<JavaExec>().configureEach {
    inputs.files(paper, paperJson, sidebarServers.values)
    doFirst {
        workingDir.mkdirs()
        systemProperty("hud.paper", paper.asPath)
        systemProperty("hud.paperJson", paperJson.asPath)
        sidebarServers.forEach { (version, server) -> systemProperty("hud.spigot.$version", server.asPath) }
    }
}
