group = "com.svet"
version = "0.0.1"
description = "Application for configuring config capture regions"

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

    implementation(libs.kotlin.logging.jvm)
    implementation(libs.logback.classic)
}

// захват экрана загружает нативную библиотеку
tasks.withType<JavaExec>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.jar {
    manifest {
        attributes(
            "Main-Class" to "com.svet.ConfiguratorKt"
        )
    }

    /*duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get().filter { it.name.endsWith("jar") }.map { zipTree(it) }
    })*/
}
