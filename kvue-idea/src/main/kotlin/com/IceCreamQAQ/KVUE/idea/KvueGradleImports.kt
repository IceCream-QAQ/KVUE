package com.IceCreamQAQ.KVUE.idea

import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.*
import com.intellij.openapi.project.Project
import java.nio.file.Path

/** State is cached by IDEA, never read from a project's checked-in configuration. */
data class KvueTarget(
    var id: String = "",
    var roots: List<String> = emptyList(),
    var version: String = "",
    var classpath: List<String> = emptyList(),
    var plugin: String = "",
    var components: String = "",
    var compilerEnabled: Boolean = true,
    var problem: String = "",
    var diagnosticsVersion: String = "",
)

@Service(Service.Level.PROJECT)
@State(name = "KvueGradleImports", storages = [Storage(StoragePathMacros.CACHE_FILE)])
class KvueGradleImports(private val project: Project) : PersistentStateComponent<KvueGradleImports.Cache>, Disposable {
    class Cache(var builds: Map<String, List<KvueTarget>> = emptyMap())
    @Volatile private var cached = Cache()
    @Volatile internal var revision = 0L
        private set

    override fun getState() = cached
    override fun loadState(state: Cache) { cached = state }
    internal fun roots() = cached.builds.keys
    internal fun targets(): List<KvueTarget> =
        if (TrustedProjects.isProjectTrusted(project)) cached.builds.values.flatten() else emptyList()

    @Synchronized internal fun replace(root: String, entries: List<KvueTarget>) {
        if (entries.isEmpty() && root !in cached.builds) return
        // A new sync can replace a SNAPSHOT in place even when all paths match.
        cached = Cache(if (entries.isEmpty()) cached.builds - root else cached.builds + (root to entries))
        revision++
        project.service<KvueProjectService>().requestExternalRefresh()
    }

    @Synchronized internal fun remove(roots: Set<String>) {
        if (roots.none { it in cached.builds }) return
        cached = Cache(cached.builds - roots)
        revision++
        project.service<KvueProjectService>().requestExternalRefresh()
    }
    override fun dispose() { cached = Cache() }
}

/** No project-wide version guess. Ambiguous source sets stay on the bundled generator. */
internal class TargetIndex(targets: List<KvueTarget>) {
    private val roots = targets.flatMap { target ->
        target.roots.map { Path.of(it).normalize() to target }
    }.groupBy({ it.first }, { it.second })

    // Called by annotators as well as scans. Lookup cost depends on path depth,
    // not the number of modules in the imported build.
    fun owners(path: Path): List<KvueTarget> {
        var dir: Path? = path.normalize()
        while (dir != null) {
            roots[dir]?.let { return it }
            dir = dir.parent
        }
        return emptyList()
    }

    fun candidates(paths: Collection<Path>): Set<KvueTarget> = buildSet {
        for (path in paths) addAll(owners(path))
    }
}
