plugins {
    kotlin("multiplatform")
    id("com.google.devtools.ksp")
    id("com.icecreamqaq.kvue")
}

repositories { mavenCentral() }

kotlin {
    js {
        useEsModules()
        browser()
        binaries.executable()
    }
    sourceSets.jsMain.dependencies { implementation(project(":kvui")) }
}

kvue {
    runtimeProject.set(":kvue-runtime")
    processorProject.set(":kvue-ksp")
    compilerProject.set(":kvue-compiler-plugin-kotlin-2.3.21")
    processTests.set(false)
}
