plugins {
    kotlin("jvm")
}

apply(from = rootProject.file("gradle/legacy-nms.gradle.kts"))

dependencies {
    compileOnly("org.spigotmc:spigot:1.8.8-R0.1-SNAPSHOT")
}
