plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
    application
}

kotlin { jvmToolchain(21) }

application { mainClass.set("dev.fediim.anysdui.sample.booking.agent.MainKt") }

sourceSets.main {
    resources.srcDir(rootProject.file("../contract/catalogs"))
    resources.srcDir(rootProject.file("../contract/a2ui"))
    resources.srcDir(rootProject.file("../compose-quickstart/src/commonMain/composeResources/files"))
}

dependencies {
    implementation("dev.fediim:anysdui-agent:1.0.0-alpha06")
    implementation(project(":booking-wire"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    compileOnly(libs.compose.runtime)

    testImplementation(libs.kotlin.testJunit)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.websockets)
    testImplementation(libs.ktor.client.mock)
    testImplementation("dev.fediim:anysdui-compose-testing:1.0.0-alpha06")
    testImplementation("dev.fediim:anysdui-compose-foundation:1.0.0-alpha06")
    testImplementation("dev.fediim:anysdui-compose-material3:1.0.0-alpha06")
    testImplementation(compose.desktop.currentOs)
}

tasks.withType<Test>().configureEach {
    systemProperty("java.awt.headless", "true")
}
