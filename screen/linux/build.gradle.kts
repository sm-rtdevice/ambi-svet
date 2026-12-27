group = "com.svet"
version = "0.0.1"
description = "Native screen capture for Linux (Wayland)"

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

// C-библиотека собирается только на Linux и попадает в ресурсы jar: native/libsvetscreen.so
// Нужны пакеты: gcc pkg-config libpipewire-0.3-dev libglib2.0-dev
val compileNative = tasks.register<Exec>("compileNative") {
    description = "compile native capture library for Linux"
    val linux = System.getProperty("os.name") == "Linux"
    val source = layout.projectDirectory.file("src/main/c/svetscreen.c").asFile
    val outputDirectory = layout.buildDirectory.dir("native").get().asFile
    val library = outputDirectory.resolve("native/libsvetscreen.so")

    inputs.file(source)
    outputs.dir(outputDirectory)
    onlyIf { linux }
    doFirst { library.parentFile.mkdirs() }
    // оболочка нужна для подстановки флагов pkg-config
    commandLine(
        "sh", "-c",
        "gcc -std=gnu11 -shared -fPIC -O2 -Wall -Wextra \"$1\" -o \"$2\" " +
            "$(pkg-config --cflags --libs libpipewire-0.3 gio-unix-2.0)",
        "sh", source.absolutePath, library.absolutePath
    )
}

tasks.processResources {
    from(compileNative)
}
