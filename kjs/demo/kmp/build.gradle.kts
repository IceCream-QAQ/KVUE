plugins {
    kotlin("multiplatform") version "2.5.0"
    id("com.google.devtools.ksp") version "2.3.12"
    id("com.icecreamqaq.kvue")
}

repositories {
    exclusiveContent {
        forRepository { maven { url = uri(providers.gradleProperty("kvueRepo").get()) } }
        filter {
            includeGroup("com.icecreamqaq.kvue")
            if (file(providers.gradleProperty("kvueRepo").get()).resolve("com/evil-kt/kjs").isDirectory)
                includeGroup("com.evil-kt.kjs")
        }
    }
    mavenCentral()
}

val release = providers.gradleProperty("kvueVersion").get()
kotlin {
    js {
        nodejs()
        binaries.executable()
    }
    sourceSets.jsMain.dependencies { implementation("com.icecreamqaq.kvue:kvui:$release") }
}
kvue { processTests.set(false) }

tasks.register("verifyArtifacts") {
    val pluginVersion = kvue.version.get()
    val repo = file(providers.gradleProperty("kvueRepo").get()).resolve("com/icecreamqaq/kvue")
    val libraries = configurations.named("jsCompileClasspath")
    val processors = configurations.named("kspKotlinJsProcessorClasspath")
    val plugins = configurations.named("kotlinCompilerPluginClasspathJsMain")
    doLast {
        check(pluginVersion == release) { "Expected KVUE plugin $release, got $pluginVersion" }
        fun verify(files: Set<File>, artifact: String, ext: String) {
            val dir = repo.resolve("$artifact/$release")
            val actual = if (release.endsWith("-SNAPSHOT")) {
                val metadata = dir.resolve("maven-metadata.xml").readText()
                val stamp = metadata.substringAfter("<timestamp>").substringBefore("</timestamp>")
                val number = metadata.substringAfter("<buildNumber>").substringBefore("</buildNumber>")
                require(stamp.matches(Regex("""\d{8}\.\d{6}""")) && number.toIntOrNull() != null)
                release.removeSuffix("SNAPSHOT") + stamp + "-" + number
            } else release
            val expected = dir.resolve("$artifact-$actual.$ext").canonicalFile
            check(files.any { it.canonicalFile == expected ||
                actual!=release && it.name=="$artifact-$release.$ext" && it.readBytes().contentEquals(expected.readBytes()) }) {
                "Dependency did not resolve to $expected"
            }
        }
        val klibs = libraries.get().files
        verify(klibs, "kvue-runtime-js", "klib")
        verify(klibs, "kvui-js", "klib")
        check(klibs.count { it.name == "kjs-annotations-js-0.0.6.klib" } == 1)
        for (name in listOf("kotlin-dom-api-compat", "kotlin-stdlib-js")) {
            val files = klibs.filter { it.name.startsWith("$name-") && it.extension == "klib" }
            check(files.size == 1) { "Expected one $name KLIB, got $files" }
        }
        verify(processors.get().files, "kvue-ksp", "jar")
        verify(processors.get().files, "kvue-codegen-core", "jar")
        verify(plugins.get().files, "kvue-compiler-plugin", "jar")
        verify(plugins.get().files, "kvue-diagnostics-core-jvm", "jar")
        println("Verified KVUE $release plugin, KLIBs, KSP, compiler plugin and kjs annotations")
    }
}
