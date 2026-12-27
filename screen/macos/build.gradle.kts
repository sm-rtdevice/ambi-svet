group = "com.svet"
version = "0.0.1"
description = "Native screen capture for macOS"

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

dependencies {
    implementation(project(":core"))
}

// Swift-библиотека собирается только на macOS и попадает в ресурсы jar: native/libsvetscreen.dylib
val compileSwift = tasks.register<Exec>("compileSwift") {
    description = "compile native capture library for macOS"
    val macOs = System.getProperty("os.name").startsWith("Mac")
    val source = layout.projectDirectory.file("src/main/swift/ScreenCapture.swift").asFile
    val outputDirectory = layout.buildDirectory.dir("swift").get().asFile
    val library = outputDirectory.resolve("native/libsvetscreen.dylib")

    inputs.file(source)
    outputs.dir(outputDirectory)
    onlyIf { macOs }
    doFirst { library.parentFile.mkdirs() }
    commandLine(
        "swiftc", "-O", "-emit-library",
        "-target", "arm64-apple-macos15.0",
        source.absolutePath,
        "-o", library.absolutePath
    )
}

tasks.processResources {
    from(compileSwift)
}
