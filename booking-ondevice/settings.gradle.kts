// On-device model A2UI Restaurant Booking sample. A standalone build; run from the repository root:
// export ANDROID_HOME=... && ./gradlew -p booking-ondevice :app:testDebugUnitTest
// export ANDROID_HOME=... && ./gradlew -p booking-ondevice :app:assembleDebug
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

rootProject.name = "booking-ondevice"

include(":app")
