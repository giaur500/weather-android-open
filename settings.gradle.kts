pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "weather-android"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":backend:openmeteo")
include(":core:domain")
include(":core:backend-api")
include(":core:plugin-quickjs")
include(":core:data")
include(":core:data-fake")
include(":core:storage")
include(":core:location")
include(":core:designsystem")
include(":core:ui")
include(":core:map")
include(":core:testing")
include(":feature:airquality")
include(":feature:daily")
include(":feature:forecast")
include(":feature:locations")
include(":feature:map")
include(":feature:metric")
include(":feature:settings")
include(":feature:sun")
