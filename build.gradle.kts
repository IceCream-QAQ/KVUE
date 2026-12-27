plugins {
    base
    // Publish JS KLIBs with the oldest supported compiler. Applications can use a newer KGP.
    kotlin("multiplatform") version "2.3.21" apply false
    kotlin("jvm") version "2.3.21" apply false
    id("com.google.devtools.ksp") version "2.3.12" apply false
    id("org.jetbrains.dokka") version "2.3.0" apply false
    id("com.icecreamqaq.kvue") apply false
}

// A local kjs checkout can supply the unreleased JS annotations to both
// the runtime and projects consuming its public KLIB dependencies.
providers.gradleProperty("kjs.annotationsRepo").orNull?.let { path ->
    val repo = rootProject.uri(path)
    subprojects {
        repositories.exclusiveContent {
            forRepository { repositories.maven { url = repo } }
            filter { includeGroup("com.evil-kt.kjs") }
        }
    }
}

apply(from = "gradle/kvue.gradle")
apply(from = "gradle/kjs.gradle")

tasks.named("check") {
    group = "verification"
    description = "Run checks owned by the runtime, UI, generation, compiler, and importer modules."
    dependsOn(
        ":kvue-runtime:check",
        ":kvui:check",
        ":kvue-diagnostics-core:check",
        ":kvue-codegen-core:check",
        ":kvue-ksp:check",
        ":kvue-compiler-plugin:check",
        ":kvue-compiler-plugin-kotlin-2.3.21:check",
        ":kvue-compiler-plugin-kotlin-2.4.0:check",
        ":js-component-importer:check",
    )
}
