plugins {
    kotlin("multiplatform")
    id("com.google.devtools.ksp")
    id("com.icecreamqaq.kvue")
}

repositories { mavenCentral() }

// Reuse the project's TypeScript importer with the same packages that the
// documentation site bundles. KSP generates the real Element Plus DSL for K2.
val generateElements by tasks.registering(Exec::class) {
    val importer = rootProject.file("tools/js-components")
    val packages = file("../node_modules")
    val output = layout.buildDirectory.dir("generated/playground-elements")
    inputs.files(file("element-plus.json"), fileTree(importer) { include("*.cjs") },
        packages.resolve("element-plus/package.json"), file("../bun.lock"))
    outputs.dir(output)
    commandLine("node", importer.resolve("generate.cjs"), "--config", file("element-plus.json"),
        "--node-modules", packages, "--out", output.get().asFile)
}

kotlin {
    js {
        useEsModules()
        browser()
        binaries.executable()
    }
    sourceSets.jsMain {
        kotlin.srcDir(generateElements)
        dependencies { implementation(project(":kvui")) }
    }
}

kvue {
    runtimeProject.set(":kvue-runtime")
    processorProject.set(":kvue-ksp")
    compilerProject.set(":kvue-compiler-plugin-kotlin-2.3.21")
    processTests.set(false)
}

// Vite uses this isolated directory for static resources. The ES modules are bundled separately.
tasks.register<Sync>("prepareDocs") {
    // Host-side diagnostics are independent of the K2 KLIBs and the preview sandbox.
    dependsOn(":kvue-diagnostics-core:jsProductionExecutableCompileSync")
    dependsOn("jsProductionExecutableCompileSync", "jsJar", ":kvue-runtime:jsJar", ":kvui:jsJar")
    into(layout.buildDirectory.dir("public"))
    from(rootProject.file("kvue-idea/src/main/resources/META-INF/pluginIcon.svg")) {
        rename { "kvue.svg" }
    }
    for (module in listOf("kvue-runtime", "kvui")) {
        dependsOn(":${module}:dokkaGeneratePublicationHtml")
        from(project(":$module").layout.buildDirectory.dir("dokka/html")) { into("dokka/$module") }
    }
}
