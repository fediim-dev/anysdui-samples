plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin { jvmToolchain(21) }

android {
    namespace = "spike.xr"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "spike.xr"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "spike"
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
        )
    testOptions {
        unitTests.all { it.testLogging.showStandardStreams = true }
    }
}

dependencies {
    implementation("dev.fediim:anysdui-runtime:1.0.0-alpha04")
    implementation("dev.fediim:anysdui-compose-basic:1.0.0-alpha04")
    implementation("dev.fediim:anysdui-compose-3d:1.0.0-alpha04")
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    // Approved by the operator for this spike only (#365, 2026-10-22); not a dependency of the
    // product.
    implementation("androidx.xr.compose:compose:1.0.0-beta02")
    testImplementation(libs.kotlin.testJunit)
}
