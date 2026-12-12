plugins {
    kotlin("multiplatform")
    id("com.google.devtools.ksp")
    id("com.icecreamqaq.kvue")
}

repositories {
    exclusiveContent {
        forRepository { maven { url = uri(providers.gradleProperty("kvueRepo").get()) } }
        filter { includeGroup("com.icecreamqaq.kvue") }
    }
    mavenCentral()
}

kotlin {
    js {
        nodejs()
        binaries.executable()
    }
    sourceSets.jsMain {
        if (providers.gradleProperty("negative").isPresent) kotlin.srcDir("negative")
        dependencies { implementation("com.icecreamqaq.kvue:kvui:${providers.gradleProperty("kvueVersion").get()}") }
    }
}

kvue { processTests.set(false) }

val expectedCompiler = providers.gradleProperty("expectedArtifact").get()
val expectedVersion = providers.gradleProperty("testKotlin").get()
tasks.register("verifyArtifacts") {
    doLast {
        fun modules(configuration: String) = configurations.getByName(configuration)
            .incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion }
        val plugins = modules("kotlinCompilerPluginClasspathJsMain").filter { it.group == "com.icecreamqaq.kvue" }
        check(plugins.singleOrNull()?.name == expectedCompiler) { "Expected $expectedCompiler, got $plugins" }
        val libraries = modules("jsCompileClasspath")
        for (name in listOf("kotlin-stdlib-js", "kotlin-dom-api-compat")) {
            val dependency = libraries.single { it.group == "org.jetbrains.kotlin" && it.name == name }
            check(dependency.version == expectedVersion) { "$dependency displaced Kotlin $expectedVersion" }
        }
        println("Kotlin $expectedVersion uses $expectedCompiler")
    }
}
