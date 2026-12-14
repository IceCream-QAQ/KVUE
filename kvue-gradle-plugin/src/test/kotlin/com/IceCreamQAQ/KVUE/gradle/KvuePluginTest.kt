package com.IceCreamQAQ.KVUE.gradle

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KvuePluginTest {
    @get:Rule val temporary = TemporaryFolder()
    private val pluginVersion = System.getProperty("kvue.plugin.version")

    @Test fun configuresDownstreamDependenciesSourcesAndTaskOrder() {
        val project = temporary.newFolder("consumer")
        project.resolve("settings.gradle.kts").writeText(settings("consumer"))
        project.resolve("kvue.components.json").writeText("""{"libraries":[{"module":"widgets","package":"widgets","exports":"*"}]}""")
        project.resolve("build.gradle.kts").writeText("""
            import org.gradle.api.tasks.TaskProvider
            import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
            import com.IceCreamQAQ.KVUE.gradle.KvueExtension
            plugins {
                kotlin("multiplatform") version "2.4.21"
                id("com.google.devtools.ksp") version "2.3.12"
                id("com.icecreamqaq.kvue") version "$pluginVersion"
            }
            repositories { mavenCentral() }
            kotlin { js { browser() } }
            kvue { version.set("$pluginVersion") }
            tasks.register("verifyWiring") {
                doLast {
                    check(configurations.getByName("jsMainApi").dependencies.any { it.group == "com.icecreamqaq.kvue" && it.name == "kvue-runtime" })
                    check(configurations.getByName("kspJs").dependencies.any { it.group == "com.icecreamqaq.kvue" && it.name == "kvue-ksp" })
                    check(configurations.getByName("kspJsTest").dependencies.any { it.name == "kvue-ksp" })
                    val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
                    val exposed = project.extensions.getByType(KvueExtension::class.java).exposeGeneratedSources.get()
                    check(kotlin.sourceSets.getByName("jsMain").kotlin.srcDirs.any {
                        it.path.replace('\\', '/').endsWith("generated/kvue/js-components/kotlin")
                    } == exposed)
                    val generation = tasks.getByName("generateKvueJsComponents")
                    check(tasks.getByName("kspKotlinJs").dependsOn.filterIsInstance<TaskProvider<*>>().any { it.name == generation.name })
                    check(tasks.findByName("generateKvueJsTestComponents") == null)
                    println("KVUE downstream wiring verified")
                }
            }
        """.trimIndent())
        for (exposed in listOf(true, false)) {
            val result = GradleRunner.create().withProjectDir(project)
                .withArguments("verifyWiring", "-Pkvue.exposeGeneratedSources=$exposed", "--stacktrace", "--console=plain").build()
            assertTrue(result.output.contains("KVUE downstream wiring verified"))
        }
    }

    @Test fun componentInputsFollowReexportsButIgnoreKotlinOutputAndUnrelatedPackages() {
        val project = temporary.newFolder("imports")
        project.resolve("settings.gradle.kts").writeText(settings("imports"))
        project.resolve("build.gradle.kts").writeText("""
            plugins {
                kotlin("multiplatform") version "2.4.21"
                id("com.google.devtools.ksp") version "2.3.12"
                id("com.icecreamqaq.kvue") version "$pluginVersion"
            }
            repositories { mavenCentral() }
            kotlin { js { nodejs() } }
            kvue {
                addRuntimeDependency.set(false)
                addProcessorDependency.set(false)
                compilerPluginEnabled.set(false)
                processTests.set(false)
            }
        """.trimIndent())
        project.resolve("kvue.components.json").writeText("""
            {"libraries":[{"module":"widgets","package":"widgets","declarations":"index.d.ts","exports":"*"}]}
        """.trimIndent())
        val entry = project.resolve("index.d.ts")
        entry.writeText("export * from './buttons'")
        val buttons = project.resolve("buttons.d.ts")
        fun component(name: String) =
            "export declare const $name: new () => { \$props: { title: string }; \$slots: {}; \$emit: {} }"
        buttons.writeText(component("Primary"))
        val generated = project.resolve("build/generated/kvue/js-components/kotlin/widgets")
        fun generate(expected: TaskOutcome? = null) {
            val result = GradleRunner.create().withProjectDir(project)
                .withArguments("generateKvueJsComponents", "--console=plain", "--stacktrace").build()
            if (expected != null) assertEquals(expected, result.task(":generateKvueJsComponents")?.outcome, result.output)
        }
        generate(TaskOutcome.SUCCESS)
        assertTrue(generated.resolve("Primary.kt").isFile)
        // A new dependency list is snapshotted by Gradle on the following build.
        generate()
        val modules = project.resolve("build/js/node_modules")
        for (file in listOf("imports-test/kotlin/imports.mjs", "other/unused.d.ts")) {
            modules.resolve(file).apply { parentFile.mkdirs(); writeText("export const unrelated = true") }
        }
        generate(TaskOutcome.UP_TO_DATE)
        buttons.appendText("\n" + component("Secondary"))
        generate(TaskOutcome.SUCCESS)
        assertTrue(generated.resolve("Secondary.kt").isFile)
        // A higher-priority file appears without changing either .d.ts file.
        val preferred = project.resolve("buttons.ts")
        preferred.writeText(component("Preferred"))
        generate(TaskOutcome.SUCCESS)
        assertTrue(generated.resolve("Preferred.kt").isFile)
        assertTrue(preferred.delete())
        generate(TaskOutcome.SUCCESS)
        assertTrue(generated.resolve("Secondary.kt").isFile)
        entry.writeText(component("Replacement"))
        generate(TaskOutcome.SUCCESS)
        assertTrue(generated.resolve("Replacement.kt").isFile)
        assertTrue(!generated.resolve("Primary.kt").exists())
    }

    @Test fun artifactVersionsDefaultToThePluginVersion() {
        val project = temporary.newFolder("default-version")
        project.resolve("settings.gradle.kts").writeText(settings("default-version"))
        project.resolve("build.gradle.kts").writeText("""
            import com.IceCreamQAQ.KVUE.gradle.KvueExtension
            plugins {
                kotlin("multiplatform") version "2.4.21"
                id("com.google.devtools.ksp") version "2.3.12"
                id("com.icecreamqaq.kvue") version "$pluginVersion"
            }
            repositories { mavenCentral() }
            kotlin { js { browser() } }
            tasks.register("verifyVersions") {
                doLast {
                    val expected = "$pluginVersion"
                    check(project.extensions.getByType(KvueExtension::class.java).version.get() == expected)
                    check(configurations.getByName("jsMainApi").dependencies.single { it.name == "kvue-runtime" }.version == expected)
                    check(configurations.getByName("kspJs").dependencies.single { it.name == "kvue-ksp" }.version == expected)
                    check(configurations.filter { it.name.startsWith("kotlinCompilerPluginClasspath") }.flatMap { it.dependencies }
                        .any { it.name == "kvue-compiler-plugin" && it.version == expected })
                    println("KVUE artifact versions follow the plugin version")
                }
            }
        """.trimIndent())
        val result = GradleRunner.create().withProjectDir(project)
            .withArguments("verifyVersions", "--stacktrace", "--console=plain").build()
        assertTrue(result.output.contains("KVUE artifact versions follow the plugin version"), result.output)
    }

    @Test fun reportsMissingRequiredPluginsWithoutApplyingThemImplicitly() {
        val project = temporary.newFolder("missing-plugins")
        project.resolve("settings.gradle.kts").writeText(settings("missing-plugins"))
        project.resolve("build.gradle.kts").writeText("plugins { id(\"com.icecreamqaq.kvue\") version \"$pluginVersion\" }")
        val result = GradleRunner.create().withProjectDir(project).withArguments("help", "--stacktrace").buildAndFail()
        assertTrue(result.output.contains("requires the Kotlin Multiplatform and official com.google.devtools.ksp plugins"), result.output)
    }

    private fun settings(name: String) = """
        pluginManagement {
            repositories {
                maven { url = uri("${System.getProperty("kvue.plugin.test.repository")}") }
                gradlePluginPortal()
                mavenCentral()
            }
        }
        rootProject.name = "$name"
    """.trimIndent()
}
