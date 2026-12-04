plugins {
    alias(libs.plugins.androidApplication) apply false
    // Puts the repository's Kotlin version on the build classpath; without it AGP's built-in Kotlin
    // is older than the
    // one the AnySDUI modules are compiled with.
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.composeCompiler) apply false
}
