group = "com.svet"
version = "0.0.1"
description = "On-screen LED strip simulator for debugging"

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

dependencies {
    implementation(project(":core"))
    runtimeOnly(project(":screen:macos"))
    runtimeOnly(project(":screen:windows"))
    runtimeOnly(project(":screen:linux"))

    implementation(libs.kotlin.logging.jvm)
    implementation(libs.logback.classic)

    implementation(libs.clikt.core)
}

// захват экрана загружает нативную библиотеку
tasks.withType<JavaExec>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.jar {
    manifest {
        attributes(
            "Main-Class" to "com.svet.SimulatorKt"
        )
    }
}
