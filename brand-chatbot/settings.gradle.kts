// Design-system chatbot sample (#1289). A standalone build: the repository's root build does not
// include it. Run from the repository root: ./gradlew -p brand-chatbot <task>
// A `-p` build reads no root local.properties: export ANDROID_HOME first.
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

rootProject.name = "brand-chatbot"

// Which design-system variant the chat app and the synced catalog use: "android" (an AAR wrapped
// by thin components) or "kmp" (Kotlin Multiplatform sources annotated directly).
val acmeVariant = providers.gradleProperty("acme.variant").getOrElse("android")

if (acmeVariant !in setOf("android", "kmp")) {
    error("acme.variant must be 'android' or 'kmp', got '$acmeVariant'")
}

include(
    ":acme-designsystem",
    ":acme-sdui-android",
    ":acme-sdui-kmp",
    ":chat-wire",
    ":chat-agent",
    ":chat-app",
)
