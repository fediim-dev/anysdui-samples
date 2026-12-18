// Server-model A2UI Restaurant Booking sample. A standalone build; run from the repository root:
// ./gradlew -p booking-server :booking-agent:test
// ./gradlew -p booking-server :booking-agent:run
// export ANDROID_HOME=... && ./gradlew -p booking-server :booking-app:assembleDebug
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // Until AnySDUI is on Maven Central: run `make publish-local` in anysdui-kmp first.
        mavenLocal { content { includeGroup("dev.fediim") } }
    }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "booking-server"

include(
    ":booking-wire",
    ":booking-agent",
    ":booking-app",
)
