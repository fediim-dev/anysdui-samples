// Thai Food & Restaurant A2UI sample using AnySDUI SemanticSpecFormatFactory.
// Standalone build; run from the repository root:
// ./gradlew -p thai-food-semantic :thai-agent:test
// ./gradlew -p thai-food-semantic :thai-agent:run
// export ANDROID_HOME=... && ./gradlew -p thai-food-semantic :thai-app:assembleDebug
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

rootProject.name = "thai-food-semantic"

include(
    ":thai-wire",
    ":thai-agent",
    ":thai-app",
)
