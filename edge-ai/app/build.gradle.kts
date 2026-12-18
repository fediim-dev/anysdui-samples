plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin { jvmToolchain(21) }

android {
    namespace = "dev.fediim.anysdui.sample.edgeai"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "dev.fediim.anysdui.sample.edgeai"
        minSdk = 31
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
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
    implementation("dev.fediim:anysdui-agent:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-runtime:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-foundation:1.0.0-alpha06")
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    // The two on-device model runtimes: Gemini Nano through ML Kit's Prompt API, and LiteRT-LM.
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.0")
    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:${libs.versions.kotlinx.coroutines.get()}"
    )
    testImplementation(libs.kotlin.testJunit)
}
