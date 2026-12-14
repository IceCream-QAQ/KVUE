plugins {
    kotlin("multiplatform")
    `maven-publish`
}

description = "Component and call diagnostics shared by KVUE's KSP, IR, IDE and Playground adapters."
repositories { mavenCentral() }
kotlin {
    jvmToolchain(21)
    jvm()
    js {
        useEsModules()
        nodejs()
        binaries.executable()
    }
    sourceSets {
        commonMain.dependencies { implementation(kotlin("stdlib")) }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
