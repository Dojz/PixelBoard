rootProject.name = "pixelboard-patches"

pluginManagement {
    repositories {
        gradlePluginPortal { content { excludeGroupByRegex("app\\.morphe.*") } }
        google()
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

