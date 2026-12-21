import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.jvm.tasks.Jar

val artifactName = extensions.getByType<BasePluginExtension>().archivesName.get()
val featureName = project.name.replaceFirstChar { it.uppercase() }

val dokkaHtmlJar = tasks.register<Jar>("dokkaHtmlJar") {
    dependsOn(tasks.named("dokkaGeneratePublicationHtml"))
    archiveClassifier.set("javadoc")
    from(layout.buildDirectory.dir("dokka/html"))
}

extensions.configure<PublishingExtension> {
    repositories {
        // Keep verification-only native artifacts out of the release repository.
        providers.gradleProperty("presentationRepository").orNull?.let { directory ->
            maven {
                name = "presentation"
                url = uri(directory)
            }
        }
        maven {
            name = "titleManagerLocal"
            url = layout.buildDirectory.dir("titlemanager-local-maven").get().asFile.toURI()
        }
    }

    publications.withType<MavenPublication>().configureEach {
        artifact(dokkaHtmlJar)

        artifactId = when (name) {
            "kotlinMultiplatform" -> artifactName
            else -> "$artifactName-$name"
        }

        pom {
            name.set("TitleManager $featureName")
            description.set(project.description)
            url.set("https://titlemanager.tarkan.dev")
            licenses {
                license {
                    name.set("Apache License, Version 2.0")
                    url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                }
            }
            developers {
                developer {
                    id.set("Puharesource")
                    name.set("Puharesource")
                }
            }
            scm {
                connection.set("scm:git:https://github.com/Puharesource/TitleManager.git")
                developerConnection.set("scm:git:ssh://git@github.com/Puharesource/TitleManager.git")
                url.set("https://github.com/Puharesource/TitleManager")
            }
        }
    }
}
