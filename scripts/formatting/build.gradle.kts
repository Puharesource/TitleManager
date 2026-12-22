import com.diffplug.spotless.LineEnding

plugins {
    id("com.diffplug.spotless") version "8.12.0"
}

repositories {
    mavenCentral()
}

layout.buildDirectory.set(layout.projectDirectory.dir("scripts/formatting/build"))

val excluded = file("scripts/formatting/excluded-directories.txt").readLines().toSet()
val manifest = providers.gradleProperty("formatFiles").orNull ?: error("Supply -PformatFiles=<NUL-separated path list>")
val root = rootDir.toPath().toRealPath()
val paths = file(manifest)
    .readBytes()
    .decodeToString(throwOnInvalidSequence = true)
    .split('\u0000')
    .filter { it.endsWith(".kt") || it.endsWith(".gradle.kts") }
    .filter { path -> path.split('/').none { it in excluded } }
    .map { path ->
        require('\\' !in path && path.split('/').none { it in listOf("", ".", "..") }) {
            "Expected a repository-relative Git path: $path"
        }
        val target = root.resolve(path)
        require(target.startsWith(root) && target.toRealPath() == target && target.toFile().isFile) {
            "Expected a regular file without symbolic links: $path"
        }
        target.toFile()
    }

spotless {
    lineEndings = LineEnding.UNIX
    kotlin {
        target(files(paths))
        ktlint("1.8.0").setEditorConfigPath(file(".editorconfig"))
    }
}
