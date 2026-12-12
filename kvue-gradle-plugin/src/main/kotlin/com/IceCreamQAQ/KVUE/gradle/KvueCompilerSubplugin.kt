package com.IceCreamQAQ.KVUE.gradle

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.buildtools.api.ExperimentalBuildToolsApi
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilerPluginSupportPlugin
import org.jetbrains.kotlin.gradle.plugin.SubpluginArtifact
import org.jetbrains.kotlin.gradle.plugin.SubpluginOption
import org.jetbrains.kotlin.gradle.plugin.getKotlinPluginVersion

// Both the extension registration and diagnostic reporter changed binary signatures.
// Only promote a compiler after the positive and negative consumer tests pass.
internal fun compilerArtifact(version: String): String = when (version) {
    "2.3.21" -> "kvue-compiler-plugin-kotlin-2.3.21"
    "2.4.0", "2.4.10" -> "kvue-compiler-plugin-kotlin-2.4.0"
    "2.4.20", "2.4.21", "2.5.0" -> "kvue-compiler-plugin"
    else -> throw GradleException("KVUE has no verified compiler plugin for Kotlin $version. " +
        "Use Kotlin 2.3.21, 2.4.0, 2.4.10, 2.4.20, 2.4.21 or 2.5.0.")
}

/** Adds call-site binding and inline slot transforms to the Kotlin compiler, independently of KSP. */
class KvueCompilerSubplugin : KotlinCompilerPluginSupportPlugin {
    private lateinit var project: Project
    override fun apply(target: Project) { project = target }
    private val extension get() = project.extensions.getByType(KvueExtension::class.java)

    // Read lazily: reading compilerVersion during apply() would finalize the user's DSL.
    @OptIn(ExperimentalKotlinGradlePluginApi::class, ExperimentalBuildToolsApi::class)
    private val artifact by lazy {
        val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
        compilerArtifact(kotlin.compilerVersion.orNull ?: project.getKotlinPluginVersion())
    }

    override fun isApplicable(kotlinCompilation: KotlinCompilation<*>): Boolean =
        extension.compilerPluginEnabled.get() && kotlinCompilation.target.name == extension.targetName.get() &&
            kotlinCompilation.platformType.name == "js"

    override fun applyToCompilation(kotlinCompilation: KotlinCompilation<*>): Provider<List<SubpluginOption>> {
        extension.compilerProject.orNull?.let { localProject ->
            val module = "com.icecreamqaq.kvue:$artifact"
            project.configurations.matching { it.name.startsWith("kotlinCompilerPluginClasspath") }.configureEach { configuration ->
                configuration.resolutionStrategy.dependencySubstitution { substitutions ->
                    substitutions.substitute(substitutions.module(module))
                        .using(substitutions.project(localProject))
                }
            }
        }
        return project.provider { emptyList() }
    }

    override fun getCompilerPluginId() = "com.IceCreamQAQ.KVUE.bindings"
    override fun getPluginArtifact() = SubpluginArtifact("com.icecreamqaq.kvue", artifact, extension.version.get())
}
