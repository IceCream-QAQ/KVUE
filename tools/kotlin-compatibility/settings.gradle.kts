pluginManagement {
    plugins {
        id("org.jetbrains.kotlin.multiplatform") version providers.gradleProperty("testKotlin").get()
        id("com.google.devtools.ksp") version "2.3.12"
        id("com.icecreamqaq.kvue") version providers.gradleProperty("kvueVersion").get()
    }
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri(providers.gradleProperty("kvueRepo").get()) } }
            filter { includeGroup("com.icecreamqaq.kvue") }
        }
        providers.gradleProperty("kvueCompatibilityMirror").orNull?.let { maven(it) }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "kvue-compatibility"
