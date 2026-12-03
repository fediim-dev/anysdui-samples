// The sample design system: a standalone build. Run from the repository root:
// ./gradlew -p sample-designsystem <task>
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

rootProject.name = "sample-designsystem"
