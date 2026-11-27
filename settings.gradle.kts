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

rootProject.name = "PocketSearch"
include(":app")
// What PocketSearch understands of a request, in plain Kotlin: no Android, so its tests run on the JVM alone.
include(":core")
// The contract integrations are written against, and the integrations themselves: each its own
// module, installed (or not) from PocketSearch's settings.
include(":integration-api")
include(":integrations:homeassistant")
include(":integrations:jellyfin")
include(":integrations:spotify")
include(":integrations:tasker")
