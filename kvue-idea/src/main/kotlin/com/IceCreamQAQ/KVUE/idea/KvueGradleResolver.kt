package com.IceCreamQAQ.KVUE.idea

import com.IceCreamQAQ.KVUE.idea.tooling.KvueModelBuilder
import com.IceCreamQAQ.KVUE.idea.tooling.KvueToolingModel
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.openapi.components.service
import com.intellij.openapi.externalSystem.model.DataNode
import com.intellij.openapi.externalSystem.model.project.ProjectData
import com.intellij.openapi.externalSystem.settings.ExternalSystemSettingsListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import org.gradle.tooling.model.idea.IdeaProject
import org.jetbrains.plugins.gradle.service.project.AbstractProjectResolverExtension
import org.jetbrains.plugins.gradle.settings.GradleProjectSettings
import org.jetbrains.plugins.gradle.settings.GradleSettings

/** The optional Gradle integration imports the actual selected artifacts, including substitutions. */
class KvueGradleResolver : AbstractProjectResolverExtension() {
    override fun getExtraProjectModelClasses(): Set<Class<*>> = setOf(KvueToolingModel::class.java)
    override fun getToolingExtensionsClasses(): Set<Class<*>> = setOf(KvueModelBuilder::class.java)

    override fun populateProjectExtraModels(gradleProject: IdeaProject, ideProject: DataNode<ProjectData>) {
        super.populateProjectExtraModels(gradleProject, ideProject)
        val project = resolverCtx.project
        if (project.isDisposed || !TrustedProjects.isProjectTrusted(project)) return
        val entries = resolverCtx.allBuilds.flatMap { build ->
            build.projects.flatMap { module ->
                resolverCtx.getProjectModel(module, KvueToolingModel::class.java)?.compilations.orEmpty().map { item ->
                    KvueTarget(
                        id = "${build.name}${item.id}",
                        roots = item.sourceRoots.map { it.absolutePath },
                        version = item.version,
                        diagnosticsVersion = item.diagnosticsVersion,
                        classpath = item.classpath.map { it.absolutePath },
                        plugin = item.pluginJar?.absolutePath.orEmpty(),
                        components = item.componentsFile?.absolutePath.orEmpty(),
                        compilerEnabled = item.isCompilerEnabled,
                        problem = item.problem,
                    )
                }
            }
        }
        project.service<KvueGradleImports>().replace(ideProject.data.linkedExternalProjectPath, entries)
    }
}

class KvueGradleLinks : ProjectActivity {
    override suspend fun execute(project: Project) {
        val settings = GradleSettings.getInstance(project)
        val imports = project.service<KvueGradleImports>()
        settings.subscribe(object : ExternalSystemSettingsListener<GradleProjectSettings> {
            override fun onProjectsUnlinked(linkedProjectPaths: Set<String>) = imports.remove(linkedProjectPaths)
        }, imports)
        imports.remove(imports.roots() - settings.linkedProjectsSettings.map { it.externalProjectPath }.toSet())
    }
}
