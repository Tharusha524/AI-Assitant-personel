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
        google()
        mavenCentral()
    }
}

rootProject.name = "LifePilot"

include(":app")

include(":core:common")
include(":core:designsystem")
include(":core:database")
include(":core:datastore")
include(":core:notifications")
include(":core:llm")
include(":core:documents")
include(":core:voice")
include(":core:phone")
include(":core:web")

include(":domain")
include(":agent")
include(":data")

include(":feature:onboarding")
include(":feature:dashboard")
include(":feature:tasks")
include(":feature:calendar")
include(":feature:goals")
include(":feature:habits")
include(":feature:focus")
include(":feature:projects")
include(":feature:notes")
include(":feature:finance")
include(":feature:lifestyle")
include(":feature:analytics")
include(":feature:documents")
include(":feature:study")
include(":feature:widget")
include(":feature:assistant")
include(":feature:roboface")
include(":feature:settings")
