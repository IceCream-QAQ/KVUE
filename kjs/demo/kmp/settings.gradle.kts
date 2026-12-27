pluginManagement {
    plugins {
        id("com.icecreamqaq.kvue") version providers.gradleProperty("kvueVersion").get()
    }
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri(providers.gradleProperty("kvueRepo").get()) } }
            filter { includeGroup("com.icecreamqaq.kvue") }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
rootProject.name = "dual-kmp"
