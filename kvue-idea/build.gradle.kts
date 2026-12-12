import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import java.security.MessageDigest

plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.intellij.platform") version "2.19.0"
}

group = "com.IceCreamQAQ.KVUE"
version = "0.1.0-SNAPSHOT"
repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}
kotlin { jvmToolchain(25) }
val analysisStdlib = configurations.create("analysisStdlib") { isTransitive = false }
val analysisJsStdlib = configurations.create("analysisJsStdlib") { isTransitive = false }
val analysisJsDom = configurations.create("analysisJsDom") { isTransitive = false }
dependencies {
    add(analysisStdlib.name, "org.jetbrains.kotlin:kotlin-stdlib:2.4.21")
    add(analysisJsStdlib.name, "org.jetbrains.kotlin:kotlin-stdlib-js:2.4.21@klib")
    add(analysisJsDom.name, "org.jetbrains.kotlin:kotlin-dom-api-compat:2.4.21@klib")
    implementation(project(":kvue-codegen-core")) { exclude(group = "org.jetbrains.kotlin") }
    intellijPlatform {
        val localIde = providers.gradleProperty("ideaHome")
        if (localIde.isPresent) local(localIde.get()) else intellijIdea("2026.2.3")
        bundledPlugin("org.jetbrains.kotlin")
        bundledPlugin("com.intellij.java")
        bundledPlugin("com.intellij.gradle")
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.Plugin.Java)
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.opentest4j:opentest4j:1.3.0")
}
intellijPlatform {
    pluginConfiguration {
        name = "KVUE"
        ideaVersion { sinceBuild = "262"; untilBuild = "262.*" }
    }
    buildSearchableOptions = false
    instrumentCode = false
}
tasks.processResources {
    from("../tools/js-components") { include("*.cjs"); exclude("*.test.cjs"); into("js-importer") }
    from("..") {
        include("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties")
        into("project-template")
    }
    // New projects default to the KVUE release this plugin was built with.
    val pluginVersion = version.toString()
    inputs.property("kvueVersion", pluginVersion)
    filesMatching("com/IceCreamQAQ/KVUE/idea/version.properties") { expand("version" to pluginVersion) }
}
tasks.named<JavaExec>("runIde") {
    // The sandbox keeps its Gradle model between runs, while our locally published SNAPSHOT changes.
    systemProperty("kvue.development.refreshGradleOnStartup", "true")
}
// Exercise the published binary shape rather than test doubles for ref inheritance and DSL receivers.
val runtimeKlib = layout.projectDirectory.file("../kvue-runtime/build/libs/kvue-runtime-js-0.1.0-SNAPSHOT.klib")
val kvuiKlib = layout.projectDirectory.file("../kvui/build/libs/kvui-js-0.1.0-SNAPSHOT.klib")
val prepareRuntimeKlib = tasks.register<Exec>("prepareRuntimeKlib") {
    workingDir(layout.projectDirectory.dir(".."))
    // Windows looks up a relative executable from Gradle's own directory, not workingDir; cmd.exe starts in workingDir.
    val wrapper = if (System.getProperty("os.name").startsWith("Windows")) listOf("cmd", "/c", ".\\gradlew.bat") else listOf("./gradlew")
    commandLine(wrapper + listOf("--no-daemon", "--console=plain", ":kvue-runtime:jsJar", ":kvui:jsJar"))
}
tasks.test {
    dependsOn(prepareRuntimeKlib)
    // Keep the mismatched diagnostic in the Actions log even after test artifacts expire.
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    inputs.file(runtimeKlib).withPropertyName("kvueRuntimeKlib")
    inputs.file(kvuiKlib).withPropertyName("kvuiKlib")
    maxHeapSize = "2g"
    systemProperty("idea.kotlin.plugin.use.k2", "true")
    systemProperty("kvue.test.stdlib", analysisStdlib.singleFile.absolutePath)
    systemProperty("kvue.test.js.stdlib", analysisJsStdlib.singleFile.absolutePath)
    systemProperty("kvue.test.js.dom", analysisJsDom.singleFile.absolutePath)
    systemProperty("kvue.test.runtime.klib", runtimeKlib.asFile.absolutePath)
    systemProperty("kvue.test.kvui.klib", kvuiKlib.asFile.absolutePath)
    systemProperty("kvue.plugin.version", version.toString())
    doFirst {
        // Match Maven's immutable, content-addressed KLIB paths. Reusing a mutable build/libs URL
        // can leave IDEA's persisted archive stubs describing the previous snapshot.
        for ((property, source) in listOf("kvue.test.runtime.klib" to runtimeKlib, "kvue.test.kvui.klib" to kvuiKlib)) {
            val hash = MessageDigest.getInstance("SHA-256").digest(source.asFile.readBytes())
                .joinToString("") { "%02x".format(it) }
            val target = layout.buildDirectory.file("test-klibs/$hash/${source.asFile.name}").get().asFile
            target.parentFile.mkdirs()
            if (!target.exists()) source.asFile.copyTo(target)
            systemProperty(property, target.absolutePath)
        }
    }
}
