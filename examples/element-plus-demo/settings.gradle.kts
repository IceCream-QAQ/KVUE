pluginManagement {
    plugins {
        id("com.IceCreamQAQ.KVUE") version providers.gradleProperty("kvueVersion")
            .getOrElse(file("../../gradle/kvue.version").readText().trim())
    }
    repositories {
        maven { url = uri("../../.gradle/kvue-demo-repository") }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "kvue-element-plus-demo"
