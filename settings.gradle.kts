pluginManagement {
    repositories {
        gradlePluginPortal()
        maven {
            name = "papermc"
            url = uri("https://repo.papermc.io/repository/maven-public/")
        }
    }
    includeBuild("build-logic")
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "TitleManager"

include("engine:animation")
include("engine:color")
include("engine:text")
include("engine:placeholder")
include("engine:playback")
include("minecraft:core")
include("minecraft:expressions")
include("minecraft:time")
include("minecraft:formatting")
include("minecraft:platform")
include("minecraft:sidebar")
include("minecraft:storage")
include("minecraft:authoring")
include("minecraft:yaml")
include("minecraft:json")
include("platforms:bukkit:titles")
include("platforms:bukkit:api")
include("platforms:bukkit:runtime-contracts")
include("platforms:bukkit:runtime-bukkit-api")
include("platforms:bukkit:nms:common")
include("platforms:bukkit:nms:legacy-common")
include("platforms:bukkit:nms:legacy:v1-8-r1")
include("platforms:bukkit:nms:legacy:v1-8-r2")
include("platforms:bukkit:nms:legacy:v1-8-r3")
include("platforms:bukkit:nms:legacy:v1-9-r1")
include("platforms:bukkit:nms:legacy:v1-9-r2")
include("platforms:bukkit:nms:legacy:v1-10-r1")
include("platforms:bukkit:nms:legacy:v1-11-r1")
include("platforms:bukkit:nms:legacy:v1-12-r1")
include("platforms:bukkit:nms:legacy:v1-13-r1")
include("platforms:bukkit:nms:legacy:v1-13-r2")
include("platforms:bukkit:nms:legacy:v1-14-r1")
include("platforms:bukkit:nms:legacy:v1-15-r1")
include("platforms:bukkit:nms:legacy:v1-16-r1")
include("platforms:bukkit:nms:direct:v1-20-r2")
include("platforms:bukkit:nms:direct:v1-20-r3")
include("apps:bukkit-plugin")
include("testing:platform-conformance")
include("testing:load-test")
include("testing:hud-client")
include("testing:hud-paper")
include("testing:hud-paper-json")
include("testing:hud-simulation")

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            version("okio", "3.18.2")
            version("kotlinx-coroutines", "1.11.0")
            version("kotlinx-datetime", "0.8.0")
            version("junit", "6.1.3")
            version("mockk", "1.14.13")
            version("mockbukkit", "4.134.1")
            version("sqlite-jdbc", "3.55.0.0")
            version("slf4j", "2.0.20")
            version("vault-api", "1.7.1")
            version("placeholderapi", "2.12.3")
            version("bstats", "3.2.1")

            library("kotlinx-coroutines-core", "org.jetbrains.kotlinx", "kotlinx-coroutines-core").versionRef("kotlinx-coroutines")
            library("kotlinx-datetime", "org.jetbrains.kotlinx", "kotlinx-datetime").versionRef("kotlinx-datetime")
            library("kotlinx-coroutines-test", "org.jetbrains.kotlinx", "kotlinx-coroutines-test").versionRef("kotlinx-coroutines")
            library("okio", "com.squareup.okio", "okio").versionRef("okio")
            library("junit-jupiter-params", "org.junit.jupiter", "junit-jupiter-params").versionRef("junit")
            library("mockk", "io.mockk", "mockk").versionRef("mockk")
            library("mockbukkit", "org.mockbukkit.mockbukkit", "mockbukkit-v26.3").versionRef("mockbukkit")
            library("kaml", "com.charleskorn.kaml", "kaml").version("0.104.0")
            library("snakeyaml", "org.snakeyaml", "snakeyaml-engine").version("3.2")
            library("i18n4k", "de.comahe.i18n4k", "i18n4k-core-jvm").version("0.11.2")
            library("sqlite-jdbc", "org.xerial", "sqlite-jdbc").versionRef("sqlite-jdbc")
            library("slf4j-nop", "org.slf4j", "slf4j-nop").versionRef("slf4j")
            library("vault-api", "com.github.MilkBowl", "VaultAPI").versionRef("vault-api")
            library("placeholderapi", "me.clip", "placeholderapi").versionRef("placeholderapi")
            library("bstats-bukkit", "org.bstats", "bstats-bukkit").versionRef("bstats")

            bundle("kotlinx", listOf("kotlinx-coroutines-core", "kotlinx-datetime"))
            bundle("test", listOf("junit-jupiter-params", "mockk", "kotlinx-coroutines-test"))
        }
    }
}
