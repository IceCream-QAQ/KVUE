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
    providers.gradleProperty("kvueCompatibilityMirror").orNull?.let { maven(it) }
    mavenCentral()
}

kotlin {
    js {
        nodejs()
        binaries.executable()
    }
    sourceSets.jsMain {
        if (providers.gradleProperty("negative").isPresent) kotlin.srcDir("negative")
        if (providers.gradleProperty("negativeKsp").isPresent) kotlin.srcDir("negative-ksp")
        dependencies { implementation("com.icecreamqaq.kvue:kvui:${providers.gradleProperty("kvueVersion").get()}") }
    }
}

kvue { processTests.set(false) }

val expectedCompiler = providers.gradleProperty("expectedArtifact").get()
val expectedVersion = providers.gradleProperty("testKotlin").get()
val kvueVersion = providers.gradleProperty("kvueVersion").get()
tasks.register("verifyArtifacts") {
    doLast {
        fun modules(configuration: String) = configurations.getByName(configuration)
            .incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion }
        fun verifyKvue(configuration: String, expected: Set<String>) {
            val selected = modules(configuration).filter { it.group == "com.icecreamqaq.kvue" && it.name != "kvue-diagnostics-core" }
            check(selected.map { it.name }.toSet() == expected && selected.all { it.version == kvueVersion }) {
                "$configuration expected $expected at $kvueVersion, got $selected"
            }
        }
        verifyKvue("kotlinCompilerPluginClasspathJsMain", setOf(expectedCompiler, "kvue-diagnostics-core-jvm"))
        verifyKvue("kspKotlinJsProcessorClasspath", setOf("kvue-ksp", "kvue-codegen-core", "kvue-diagnostics-core-jvm"))
        check(modules("kotlinCompilerPluginClasspathJsMain").none { it.group == "com.squareup" && it.name.startsWith("kotlinpoet") })
        val libraries = modules("jsCompileClasspath")
        check(libraries.none { it.name.startsWith("kvue-diagnostics-core") })
        for (name in listOf("kotlin-stdlib-js", "kotlin-dom-api-compat")) {
            val dependency = libraries.single { it.group == "org.jetbrains.kotlin" && it.name == name }
            check(dependency.version == expectedVersion) { "$dependency displaced Kotlin $expectedVersion" }
        }
        println("Kotlin $expectedVersion uses $expectedCompiler")
    }
}
