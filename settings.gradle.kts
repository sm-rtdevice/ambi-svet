rootProject.name = "ambient-svet"
include(":core")
include(":app")
include(":simulator")
include(":screen:macos")
include(":screen:windows")
include(":screen:linux")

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
