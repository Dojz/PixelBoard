import org.gradle.api.artifacts.repositories.MavenArtifactRepository

rootProject.name = "pixelboard-patches"

pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        gradlePluginPortal { content { excludeGroupByRegex("app\\.morphe.*") } }
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/MorpheApp/registry")
            credentials {
                username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
                password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
            }
        }
        maven { url = uri("https://jitpack.io") }
    }
}

plugins {
    id("app.morphe.patches") version "1.3.3"
}

dependencyResolutionManagement {
    repositories {
        maven("https://redirector.kotlinlang.org/maven/compose-dev") {
            content { includeGroup("org.jetbrains.skiko") }
        }
    }
}

// Use Google's public Central mirror while GitHub-hosted runners receive HTTP 429.
dependencyResolutionManagement.repositories.withType<MavenArtifactRepository>().configureEach {
    if (url.host in setOf("repo.maven.apache.org", "repo1.maven.org")) {
        setUrl("https://maven-central.storage-download.googleapis.com/maven2")
    }
}

