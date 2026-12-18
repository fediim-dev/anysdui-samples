import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform") version "2.4.0"
    id("com.android.kotlin.multiplatform.library") version "9.4.0"
    id("org.jetbrains.compose") version "1.13.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.0"
}

kotlin {
    jvmToolchain(21)
    jvm("desktop")

    android {
        namespace = "dev.fediim.anysdui.sample.quickstart.shared"
        compileSdk = 37
        minSdk = 28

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
    val anysduiBom = project.dependencies.platform("dev.fediim:anysdui-bom:1.0.0-alpha06")

    sourceSets {
        commonMain.dependencies {
            implementation(anysduiBom)
            implementation("dev.fediim:anysdui-runtime")
            implementation("dev.fediim:anysdui-validation")
            implementation("dev.fediim:anysdui-compose-foundation")
            implementation("dev.fediim:anysdui-compose-material3")
            implementation("dev.fediim:anysdui-compose-charts")
            // The charts take their colors from Vico's theme, which follows the system dark mode;
            // the app provides one with its own text and line colors.
            implementation("com.patrykandpatrick.vico:compose:3.3.1")
            implementation("dev.fediim:anysdui-compose-markdown")
            implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.material3:material3:1.13.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            implementation("org.jetbrains.compose.components:components-resources:1.13.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
        }

        getByName("desktopMain") {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
            }
        }

        getByName("desktopTest") {
            kotlin.srcDir("src/jvmTest/kotlin")
            dependencies {
                implementation(kotlin("test"))
                implementation(anysduiBom)
                implementation("dev.fediim:anysdui-compose-testing")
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
