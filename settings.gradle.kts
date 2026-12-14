
pluginManagement { includeBuild("kvue-gradle-plugin") }

rootProject.name = "KVUE"

include(":kvue-ksp")
include(":kvue-diagnostics-core", ":kvue-codegen-core", ":kvue-runtime")
include(":kvue-compiler-plugin")
for (version in listOf("2.3.21", "2.4.0")) {
    val variant = ":kvue-compiler-plugin-kotlin-$version"
    include(variant)
    project(variant).projectDir = file("kvue-compiler-plugin/variants/$version")
}
include(":kvui")
include(":js-component-importer")
project(":js-component-importer").projectDir = file("tools/js-components")

// Documentation examples use the current sources, independently of Maven publication.
if (providers.gradleProperty("kvue.docs").orNull == "true") {
    include(":docs-examples")
    project(":docs-examples").projectDir = file("docs/examples")
}

if (providers.gradleProperty("kvue.benchmark").orNull == "true") {
    include(":render-benchmark")
    project(":render-benchmark").projectDir = file("tools/render-benchmark")
}
