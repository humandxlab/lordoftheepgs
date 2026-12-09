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

rootProject.name = "lordoftheepgs"

// Pure Kotlin modules: build and test anywhere, no Android SDK needed.
include(":core:model")
include(":core:testing")
include(":core:ingest")
include(":core:pairing")

// Android modules: skipped when no Android SDK is present (set -PjvmOnly=true to force).
val jvmOnly = providers.gradleProperty("jvmOnly").orNull == "true" ||
    (System.getenv("ANDROID_HOME") == null && System.getenv("ANDROID_SDK_ROOT") == null &&
        !file("local.properties").exists())
if (!jvmOnly) {
    include(":core:designsystem")
    include(":core:data")
    include(":feature:guide")
    include(":feature:wizard")
    include(":feature:player")
    include(":feature:onboarding")
    include(":feature:vod")
    include(":feature:settings")
    include(":feature:dvr")
    include(":feature:channels")
    include(":app")
}
