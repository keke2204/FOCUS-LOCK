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
    }
}

rootProject.name = "FocusLock"

include(":app")
include(":core:common")
include(":core:design-system")
include(":core:database")
include(":core:security")
include(":enforcement:usage-monitor")
include(":enforcement:restriction-engine")
include(":enforcement:reset-scheduler")
include(":feature:onboarding")
include(":feature:home")
include(":feature:app-selection")
include(":feature:allowance")
include(":feature:focus")
include(":feature:restriction")
include(":feature:insights")
include(":feature:settings")
include(":feature:security")
