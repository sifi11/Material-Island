pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // The Dither design system's Compose library: github.com/sifi11/dither-design
        maven("https://jitpack.io") { content { includeGroup("com.github.sifi11") } }
    }
}

rootProject.name = "Material Island"
include(":app")
