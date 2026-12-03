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

rootProject.name = "ondevicellm"

include(":polish-core") // portable logic (Kotlin Multiplatform, no Android APIs)
include(":app")         // Android demo: the swipe-to-polish EditText
