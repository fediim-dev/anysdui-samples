// Throwaway spike for #366. A standalone build: the repository's root build does not include it.
// Run from the repository root: ./gradlew -p edge-ai-spike <task>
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

rootProject.name = "edge-ai-spike"

include(":app")
