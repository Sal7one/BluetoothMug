pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "still"
include(":pipeline", ":ble", ":ble-android", ":mug", ":app")
include(":test-peripheral")
