rootProject.name = "ambient-svet"
include(":core")
include(":app")
include(":configurator")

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
