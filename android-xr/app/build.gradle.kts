plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin { jvmToolchain(21) }

android {
    namespace = "dev.fediim.anysdui.sample.xr"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "dev.fediim.anysdui.sample.xr"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    // The catalogs and the fixtures are read from the contract/ copies at the repository root.
    sourceSets["main"]
        .assets
        .srcDirs(
            "src/main/assets",
            rootDir.resolve("../contract/catalogs"),
            rootDir.resolve("../contract/fixtures"),
            rootDir.resolve("../contract/catalogs/compose-xr/examples"),
        )
    testOptions {
        unitTests.all { it.testLogging.showStandardStreams = true }
    }
}

dependencies {
    implementation(libs.anysdui.runtime)
    implementation(libs.anysdui.compose.foundation)
    implementation(libs.anysdui.compose.threed)
    // XrSpatialSurface and XrOrbiter; brings the beta androidx.xr.compose with it.
    implementation(libs.anysdui.compose.xr)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    // requestFullSpace / requestHomeSpace for the space buttons.
    implementation(libs.androidx.xr.compose)
    testImplementation(libs.kotlin.testJunit)
}
