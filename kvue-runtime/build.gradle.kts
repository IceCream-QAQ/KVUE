plugins {
    kotlin("multiplatform")
    id("com.google.devtools.ksp")
    id("com.icecreamqaq.kvue")
    `maven-publish`
}

description = "Kotlin/JS runtime and Vue bindings for reactive KVUE components."
repositories { mavenCentral() }
kotlin {
    js {
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                    webpackConfig.configDirectory = rootProject.file("gradle/webpack")
                }
            }
        }
    }
    sourceSets {
        jsMain {
            kotlin.srcDir("src/main/kotlin")
            dependencies {
                api(npm("vue", "3.5.44"))
                api(kotlin("dom-api-compat"))
                api("com.evil-kt.kjs:kjs-annotations:0.0.6")
            }
        }
        jsTest.dependencies { implementation(kotlin("test")) }
    }
}

kvue {
    addRuntimeDependency.set(false)
    // Only test fixtures need generated component declarations.
    addProcessorDependency.set(false)
    compilerProject.set(":kvue-compiler-plugin-kotlin-2.3.21")
}
dependencies { add("kspJsTest", project(":kvue-ksp")) }
