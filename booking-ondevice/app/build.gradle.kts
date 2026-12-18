plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin { jvmToolchain(21) }

android {
    namespace = "dev.fediim.anysdui.sample.booking.ondevice"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "dev.fediim.anysdui.sample.booking.ondevice"
        minSdk = 31
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    packaging {
        jniLibs {
            // Extract NPU dispatch libraries to applicationInfo.nativeLibraryDir for Backend.NPU.
            useLegacyPackaging = true
        }
    }
    sourceSets["main"]
        .assets
        .srcDirs(
            "src/main/assets",
            rootDir.resolve("../contract/catalogs"),
            rootDir.resolve("../contract/a2ui"),
            rootDir.resolve("../compose-quickstart/src/commonMain/composeResources/files"),
        )
    testOptions {
        unitTests.all { it.testLogging.showStandardStreams = true }
    }
}

dependencies {
    implementation("dev.fediim:anysdui-agent:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-runtime:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-foundation:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-material3:1.0.0-alpha06")
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    // On-device model runtimes: Gemini Nano (ML Kit GenAI Prompt API) and LiteRT-LM + Tensor NPU.
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta4")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.1")
    implementation("com.google.ai.edge.litert:litert-npu-runtime-google-tensor:2.4.1")
    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:${libs.versions.kotlinx.coroutines.get()}"
    )
    testImplementation(libs.kotlin.testJunit)
}
