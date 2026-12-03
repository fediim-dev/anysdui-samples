plugins {
    alias(libs.plugins.androidApplication)
}

kotlin { jvmToolchain(21) }

android {
    namespace = "spike.edgeai"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "spike.edgeai"
        minSdk = 31
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "spike"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    // The catalog and the shared types are read from the contract/ copies at the repository root.
    sourceSets["main"]
        .assets
        .srcDirs(
            "src/main/assets",
            rootDir.resolve("../contract/catalogs"),
            rootDir.resolve("../contract/a2ui"),
        )
    testOptions {
        unitTests.all { it.testLogging.showStandardStreams = true }
    }
}

dependencies {
    implementation("dev.fediim:anysdui-agent:1.0.0-alpha04")
    implementation("dev.fediim:anysdui-runtime:1.0.0-alpha04")
    // Approved by the operator for this spike only (#366, 2026-10-12); not dependencies of the
    // product.
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.0")
    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:${libs.versions.kotlinx.coroutines.get()}"
    )
    testImplementation(libs.kotlin.testJunit)
}
