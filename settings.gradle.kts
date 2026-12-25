rootProject.name = "ambient-svet"
include(":core")
include(":app")
include(":configurator")
include(":screen:macos")

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
