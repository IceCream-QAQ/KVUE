plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.dokka") version "2.3.0" apply false
    `java-gradle-plugin`
    `maven-publish`
}
apply(from = "../gradle/kvue.gradle")
description = "Gradle integration for the KVUE runtime, KSP, compiler plugins and JS component imports."
repositories { mavenCentral(); gradlePluginPortal() }
kotlin { jvmToolchain(21) }
dependencies {
    // The consuming build supplies KGP. The 2.5 npm DSL is used only when present.
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
    compileOnly("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.12")
    compileOnly(localGroovy())
    testImplementation(kotlin("test-junit"))
    testImplementation(gradleTestKit())
}
gradlePlugin {
    plugins {
        create("kvue") {
            id = "com.icecreamqaq.kvue"
            implementationClass = "com.IceCreamQAQ.KVUE.gradle.KvuePlugin"
            displayName = "KVUE component generation"
            description = "Configures KVUE runtime, KSP, and third-party JS/TS component imports."
        }
    }
}
tasks.processResources {
    from("../tools/js-components") { include("*.cjs"); exclude("*.test.cjs"); into("js-importer") }
    // KvueExtension defaults the runtime, KSP and compiler plugin artifacts to this plugin's own version.
    val pluginVersion = version.toString()
    inputs.property("kvueVersion", pluginVersion)
    filesMatching("com/IceCreamQAQ/KVUE/gradle/version.properties") { expand("version" to pluginVersion) }
}
publishing { repositories { maven { name = "test"; url = layout.buildDirectory.dir("test-repository").get().asFile.toURI() } } }
tasks.test {
    dependsOn("publishAllPublicationsToTestRepository")
    systemProperty("kvue.plugin.test.repository", layout.buildDirectory.dir("test-repository").get().asFile.toURI().toString())
    systemProperty("kvue.plugin.version", version.toString())
}
