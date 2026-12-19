pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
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

rootProject.name = "VADOS-NOTES"

include(":app")
include(":core:vault")
include(":core:design")
include(":core:ui")
include(":feature:explorer")
include(":feature:markdown")
include(":feature:canvas")
include(":feature:graph")
