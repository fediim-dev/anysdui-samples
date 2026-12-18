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
    implementation(libs.anysdui.agent)
    implementation(libs.anysdui.runtime)
    implementation(libs.anysdui.compose.foundation)
    implementation(libs.anysdui.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    // On-device model runtimes: Gemini Nano (ML Kit GenAI Prompt API) and LiteRT-LM + Tensor NPU.
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.litertlm.android)
    implementation(libs.litert.npu.runtime)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.kotlin.testJunit)
}
