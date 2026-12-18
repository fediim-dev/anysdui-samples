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
    implementation("dev.fediim:anysdui-runtime:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-foundation:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-material3:1.0.0-alpha06")
    implementation("dev.fediim:anysdui-compose-media:1.0.0-alpha06")
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.websockets)
    testImplementation(libs.kotlin.testJunit)
}
