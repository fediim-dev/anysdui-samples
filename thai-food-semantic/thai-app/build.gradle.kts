plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin { jvmToolchain(21) }

android {
    namespace = "dev.fediim.anysdui.sample.thai.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "dev.fediim.anysdui.sample.thai.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    sourceSets["main"]
        .assets
        .srcDirs(
            "src/main/assets",
            "../thai-agent/src/main/resources",
            rootDir.resolve("../contract/catalogs"),
            rootDir.resolve("../compose-quickstart/src/commonMain/composeResources/files"),
        )
}

dependencies {
    implementation(project(":thai-wire"))
    implementation(libs.anysdui.runtime)
    implementation(libs.anysdui.compose.foundation)
    implementation(libs.anysdui.compose.material3)
    implementation(libs.anysdui.compose.media)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.websockets)
    testImplementation(libs.kotlin.testJunit)
}
