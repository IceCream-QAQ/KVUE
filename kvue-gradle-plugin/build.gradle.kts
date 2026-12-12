plugins {
    kotlin("jvm") version "2.4.21"
    `java-gradle-plugin`
    `maven-publish`
}
group = "com.IceCreamQAQ.KVUE"
version = "0.1.0-SNAPSHOT"
repositories { mavenCentral(); gradlePluginPortal() }
kotlin { jvmToolchain(21) }
dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    compileOnly("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.12")
    compileOnly(localGroovy())
    testImplementation(kotlin("test-junit"))
    testImplementation(gradleTestKit())
}
gradlePlugin {
    plugins {
        create("kvue") {
            id = "com.IceCreamQAQ.KVUE"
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
