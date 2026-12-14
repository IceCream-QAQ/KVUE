import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask
import java.security.MessageDigest

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("multiplatform") version "2.4.21" apply false
    id("org.jetbrains.intellij.platform") version "2.19.0"
}

apply(from = "../gradle/kvue.gradle")
repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}
// Compile every distribution against the first supported release. Only the test IDEs vary.
kotlin { jvmToolchain(21) }
val baselineBuild = "261.22158.277"
val baselineVersion = "2026.1"
val testPlatforms = mapOf(
    "261Patch" to ("2026.1.5.2" to "261.27258.169"),
    "262" to ("2026.2.3" to "262.10968.63"),
    "263" to ("2026.3" to "263.7307.200"),
)
val baselineHome = providers.gradleProperty("ideaHome")
val jsLibraryVersion = providers.gradleProperty("kvue.idea.jsVersion").getOrElse("2.5.0")
val analysisStdlib = configurations.create("analysisStdlib") { isTransitive = false }
val analysisJsStdlib = configurations.create("analysisJsStdlib") { isTransitive = false }
val analysisJsDom = configurations.create("analysisJsDom") { isTransitive = false }
val projectCodegen = configurations.create("projectCodegen") {
    isCanBeConsumed = false
    attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
}
dependencies {
    add(projectCodegen.name, project(":kvue-codegen-core"))
    add(analysisStdlib.name, "org.jetbrains.kotlin:kotlin-stdlib:2.4.21")
    add(analysisJsStdlib.name, "org.jetbrains.kotlin:kotlin-stdlib-js:$jsLibraryVersion@klib")
    add(analysisJsDom.name, "org.jetbrains.kotlin:kotlin-dom-api-compat:$jsLibraryVersion@klib")
    implementation(project(":kvue-codegen-core")) { exclude(group = "org.jetbrains.kotlin") }
    intellijPlatform {
        if (baselineHome.isPresent) local(baselineHome.get()) else intellijIdea(baselineVersion)
        pluginVerifier("1.411")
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
        ideaVersion { sinceBuild = baselineBuild; untilBuild = "263.*" }
    }
    pluginVerification {
        // All plugin dependencies ship with IDEA. Verify against the selected installations.
        // The platform Gradle plugin already adds -offline for --offline builds.
        if (!gradle.startParameter.isOffline) freeArgs.add("-offline")
        ides {
            if (baselineHome.isPresent) local(baselineHome.get())
            else create(IntelliJPlatformType.IntellijIdea, baselineVersion)
            for ((key, platform) in testPlatforms) {
                val home = providers.gradleProperty("ideaHome$key")
                if (home.isPresent) local(home.get())
                else create(IntelliJPlatformType.IntellijIdea, platform.first)
            }
        }
        failureLevel.set(listOf(
            VerifyPluginTask.FailureLevel.COMPATIBILITY_PROBLEMS,
            VerifyPluginTask.FailureLevel.MISSING_DEPENDENCIES,
            VerifyPluginTask.FailureLevel.INVALID_PLUGIN,
            VerifyPluginTask.FailureLevel.INTERNAL_API_USAGES,
        ))
    }
    buildSearchableOptions = false
    instrumentCode = false
}
// Gradle discovers this service in every linked build, even when KVUE isn't
// applied. Keep it Java-only and independent of the IDE's Kotlin runtime.
val compileTooling = tasks.register<JavaCompile>("compileTooling") {
    source("src/tooling/java")
    classpath = configurations.compileClasspath.get()
    destinationDirectory.set(layout.buildDirectory.dir("classes/kvueTooling"))
    options.release.set(8)
    options.compilerArgs.add("-Xlint:-options")
    options.encoding = "UTF-8"
}
sourceSets.main {
    output.dir(mapOf("builtBy" to compileTooling), compileTooling.flatMap { it.destinationDirectory })
    compileClasspath += files(compileTooling)
}
tasks.processResources {
    from(files("../LICENSE", "../NOTICE", "../THIRD-PARTY-NOTICES.md")) { into("META-INF") }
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
tasks.processTestResources {
    from("../tools/kotlin-compatibility/negative-ksp") { into("diagnostics") }
    from("../kvue-diagnostics-core/src/testFixtures") { into("diagnostics") }
}
tasks.named<JavaExec>("runIde") {
    // The sandbox keeps its Gradle model between runs, while our locally published SNAPSHOT changes.
    systemProperty("kvue.development.refreshGradleOnStartup", "true")
}
// Exercise the published binary shape rather than test doubles for ref inheritance and DSL receivers.
val runtimeKlib = layout.projectDirectory.file("../kvue-runtime/build/libs/kvue-runtime-js-$version.klib")
val kvuiKlib = layout.projectDirectory.file("../kvui/build/libs/kvui-js-$version.klib")
val gradleJar = layout.projectDirectory.file("../kvue-gradle-plugin/build/libs/kvue-gradle-plugin-$version.jar")
val prepareRuntimeKlib = tasks.register<Exec>("prepareRuntimeKlib") {
    workingDir(layout.projectDirectory.dir(".."))
    // Windows looks up a relative executable from Gradle's own directory, not workingDir; cmd.exe starts in workingDir.
    val wrapper = if (System.getProperty("os.name").startsWith("Windows")) listOf("cmd", "/c", ".\\gradlew.bat") else listOf("./gradlew")
    commandLine(wrapper + listOf("--no-daemon", "--console=plain", "-PkvueVersion=$version",
        ":kvue-runtime:jsJar", ":kvui:jsJar", ":kvue-gradle-plugin:jar"))
}
// The test IDE runtime need not contain javac. Keep the alternate core off its own classpath.
val diagnosticFixture = tasks.register<JavaCompile>("compileDiagnosticFixture") {
    source("src/diagnosticFixture/java")
    classpath = files()
    destinationDirectory.set(layout.buildDirectory.dir("classes/diagnosticFixture"))
    options.release.set(21)
}
tasks.withType<Test>().configureEach {
    val fixture = diagnosticFixture.flatMap { it.destinationDirectory }
    inputs.dir(fixture).withPropertyName("diagnosticFixture")
    systemProperty("kvue.test.diagnosticFixture", fixture.get().asFile.absolutePath)
    dependsOn(prepareRuntimeKlib)
    // Keep the mismatched diagnostic in the Actions log even after test artifacts expire.
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    inputs.file(runtimeKlib).withPropertyName("kvueRuntimeKlib")
    inputs.file(kvuiKlib).withPropertyName("kvuiKlib")
    inputs.file(gradleJar).withPropertyName("kvueGradleJar")
    inputs.files(projectCodegen).withPropertyName("projectCodegen")
    systemProperty("kvue.test.gradle.jar", gradleJar.asFile.absolutePath)
    systemProperty("kvue.test.codegen.cp", projectCodegen.asPath)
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

tasks.test { systemProperty("kvue.test.idea.build", baselineBuild) }
val platformTests = testPlatforms.map { (key, platform) ->
    val taskName = "testIdea$key"
    val home = providers.gradleProperty("ideaHome$key")
    intellijPlatformTesting.testIde.register(taskName) {
        if (home.isPresent) localPath.set(file(home.get()))
        else {
            type.set(IntelliJPlatformType.IntellijIdea)
            version.set(platform.first)
        }
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.Plugin.Java)
    }
    tasks.named<Test>(taskName) {
        dependsOn(tasks.testClasses)
        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath += sourceSets["test"].output
        systemProperty("kvue.test.idea.build", platform.second)
    }
}

// A Test task with no class directories can be skipped as NO-SOURCE without failing Gradle.
tasks.register("verifyIdeaCompatibility") {
    group = "verification"
    description = "Run the same KVUE plugin on each supported IDE and verify the distribution ZIP."
    val tests = listOf(tasks.named<Test>("test")) + platformTests
    dependsOn(tests, "verifyPluginStructure", "verifyPlugin")
    val results = tests.map { layout.buildDirectory.dir("test-results/${it.name}") }
    doLast {
        results.forEach { directory ->
            val report = directory.get().asFile.resolve("TEST-com.IceCreamQAQ.KVUE.idea.KvueRuntimeResolveTest.xml")
            check(report.isFile && report.readText().contains("name=\"testExpectedIdeaBuild\"")) {
                "Missing platform test result in ${report.parentFile}"
            }
        }
    }
}
