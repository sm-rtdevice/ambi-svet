group = "com.svet"
version = "0.0.1"
description = "Common library for project"

plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.allopen)
    alias(libs.plugins.kotlinx.benchmark)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

sourceSets {
    create("benchmark")
}

// бенчмарки видят код и зависимости main
kotlin.target.compilations.getByName("benchmark")
    .associateWith(kotlin.target.compilations.getByName("main"))

// JMH наследует классы состояния, поэтому они не должны быть final
allOpen {
    annotation("org.openjdk.jmh.annotations.State")
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.kotlin.logging.jvm)
    implementation(libs.logback.classic)

    implementation(libs.jackson.databind)
    implementation(libs.jackson.module.kotlin)

    implementation(libs.jserialcomm)
    implementation(libs.jtransforms)

    "benchmarkImplementation"(libs.kotlinx.benchmark.runtime)
    // нативный захват для NativeScreenCaptureBenchmark, находится через ServiceLoader
    "benchmarkRuntimeOnly"(project(":screen:macos"))
    "benchmarkRuntimeOnly"(project(":screen:windows"))
    "benchmarkRuntimeOnly"(project(":screen:linux"))

    testImplementation(libs.junit.jupiter.api)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}

benchmark {
    targets {
        register("benchmark")
    }
    configurations {
        // алгоритмы без обращения к экрану
        named("main") {
            warmups = 3
            iterations = 5
            iterationTime = 1
            iterationTimeUnit = "s"
            exclude("ScreenCapture")
        }
        // захват экрана: нужен графический сеанс и разрешение на запись экрана
        register("capture") {
            warmups = 3
            iterations = 5
            iterationTime = 2
            iterationTimeUnit = "s"
            include("ScreenCapture")
        }
        // только нативный захват, без сравнения с Robot
        register("nativeCapture") {
            warmups = 3
            iterations = 5
            iterationTime = 2
            iterationTimeUnit = "s"
            include("NativeScreenCapture")
        }
        // быстрая проверка, что все бенчмарки запускаются
        register("smoke") {
            warmups = 1
            iterations = 1
            iterationTime = 200
            iterationTimeUnit = "ms"
            exclude("ScreenCapture")
        }
    }
}

// Убирает из отчёта предупреждения JVM. Аргументы задачи форк JMH получает по наследству.
tasks.withType<JavaExec>().configureEach {
    if (name.endsWith("Benchmark")) {
        jvmArgs(
            // FFM нативного захвата
            "--enable-native-access=ALL-UNNAMED",
            // sun.misc.Unsafe внутри JMH
            "--sun-misc-unsafe-memory-access=allow"
        )
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // jSerialComm загружает нативную библиотеку
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
