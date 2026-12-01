pluginManagement {
    includeBuild("build-logic")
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
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "ArrowFlow"

include(":app")
include(":core:engine")
include(":core:levelgen")
include(":core:common")
include(":core:data")
include(":core:ads")
include(":core:billing")
include(":core:analytics")
include(":core:designsystem")
include(":feature:home")
include(":feature:game")
include(":feature:daily")
include(":feature:leaderboard")
include(":feature:shop")
include(":feature:settings")
include(":feature:onboarding")
include(":server")
include(":tools:levelbake")
include(":e2e-tests:jvm-core")
include(":e2e-tests:server-api")
include(":e2e-tests:android-app")

if (providers.gradleProperty("includeInstrumentedE2e").orNull == "true") {
    include(":e2e-tests:app-instrumented")
}
