group = "com.svet"
version = "0.0.1"
description = "Console application for LED strip modes"

plugins {
    application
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

application {
    mainClass.set("com.svet.AmbiSvetKt")
    // jSerialComm и захват экрана загружают нативные библиотеки
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

// запуск main из IDEA через Gradle идёт отдельной JavaExec-задачей
tasks.withType<JavaExec>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // ввод с консоли: длительные режимы работают до нажатия Enter
    standardInput = System.`in`
    // каталог config берётся из корня проекта
    workingDir = rootProject.projectDir
}

tasks.jar {
    manifest {
        attributes(
            "Main-Class" to "com.svet.AmbiSvetKt"
        )
    }
}
