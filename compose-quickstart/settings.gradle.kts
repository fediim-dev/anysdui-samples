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
        // Until AnySDUI is on Maven Central: run `make publish-local` in anysdui-kmp first.
        mavenLocal { content { includeGroup("dev.fediim") } }
    }
}

rootProject.name = "compose-quickstart"
