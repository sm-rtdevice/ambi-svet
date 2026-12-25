rootProject.name = "ambient-svet"
include(":core")
include(":app")
include(":configurator")
include(":screen:macos")
include(":screen:windows")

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
