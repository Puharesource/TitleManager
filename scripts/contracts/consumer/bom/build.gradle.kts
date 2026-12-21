plugins {
    application
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(25))

dependencies {
    implementation(platform("dev.tarkan.titlemanager:titlemanager-bom:${providers.gradleProperty("titleManagerCoreVersion").get()}"))
    implementation("dev.tarkan.titlemanager:engine-color-jvm")
    implementation("dev.tarkan.titlemanager:engine-animation-jvm")
    implementation("dev.tarkan.titlemanager:minecraft-json-jvm")
}

application {
    mainClass.set("Label")
}
