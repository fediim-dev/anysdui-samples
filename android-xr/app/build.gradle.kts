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
    implementation("dev.fediim:anysdui-runtime:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-foundation:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-3d:1.0.0-alpha06")
    // XrSpatialSurface and XrOrbiter; brings the beta androidx.xr.compose with it.
    implementation("dev.fediim:anysdui-compose-xr:1.0.0-alpha06")
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    // requestFullSpace / requestHomeSpace for the space buttons.
    implementation(libs.androidx.xr.compose)
    testImplementation(libs.kotlin.testJunit)
}
