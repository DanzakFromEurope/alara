pluginManagement {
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

rootProject.name = "better-myskoda"

include(":app")
include(":core:common")
include(":core:model")
include(":core:network")
include(":core:storage")
include(":core:data")
include(":core:ui")
include(":feature:onboarding")
include(":feature:garage")
include(":feature:vehicle")
