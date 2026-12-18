import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(21)
    jvm("desktop")

    android {
        namespace = "dev.fediim.anysdui.sample.quickstart.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_21
        }
        androidResources {
            enable = true
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "compose-quickstart.js"
            }
        }
        binaries.executable()
    }

    // Resolved from mavenCentral(), or mavenLocal() after `make publish-local` in anysdui-kmp.
    val anysduiBom = project.dependencies.platform(libs.anysdui.bom)

    sourceSets {
        commonMain.dependencies {
            implementation(anysduiBom)
            implementation(libs.anysdui.runtime)
            implementation(libs.anysdui.validation)
            implementation(libs.anysdui.compose.foundation)
            implementation(libs.anysdui.compose.material3)
            implementation(libs.anysdui.compose.charts)
            // The charts take their colors from Vico's theme, which follows the system dark mode;
            // the app provides one with its own text and line colors.
            implementation(libs.vico.compose)
            implementation(libs.anysdui.compose.markdown)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlinx.serialization.json)
        }

        getByName("desktopMain") {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutinesSwing)
            }
        }

        getByName("desktopTest") {
            kotlin.srcDir("src/jvmTest/kotlin")
            dependencies {
                implementation(kotlin("test"))
                implementation(anysduiBom)
                implementation(libs.anysdui.compose.testing)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "dev.fediim.anysdui.sample.quickstart.MainKt"
    }
}

compose.resources {
    packageOfResClass = "dev.fediim.anysdui.sample.quickstart.generated.resources"
}

tasks.register("jvmTest") {
    group = "verification"
    dependsOn(tasks.named("desktopTest"))
}

tasks.withType<Test>().configureEach {
    systemProperty("java.awt.headless", "true")
}
