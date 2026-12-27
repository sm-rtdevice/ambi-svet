group = "com.svet"
version = "0.0.1"
description = "Native screen capture for Windows"

plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

// DXGI и Direct3D 11 вызываются из Kotlin через FFM: нативной сборки нет, модуль компилируется на любой ОС
dependencies {
    implementation(project(":core"))

    implementation(libs.kotlin.logging.jvm)

    testImplementation(libs.junit.jupiter.api)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // тесты вызывают нативный код через FFM
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
