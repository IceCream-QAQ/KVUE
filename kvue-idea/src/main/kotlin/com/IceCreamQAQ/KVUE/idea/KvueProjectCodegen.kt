package com.IceCreamQAQ.KVUE.idea

import com.IceCreamQAQ.KVUE.codegen.ComponentModel
import com.IceCreamQAQ.KVUE.codegen.ide.IdeCodegenBridge
import com.IceCreamQAQ.KVUE.codegen.ide.IdeDiagnosticBridge
import com.intellij.openapi.progress.ProcessCanceledException
import org.jetbrains.kotlin.name.Name
import java.io.Closeable
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.CancellationException
import java.util.jar.JarFile

internal const val BINDING_CHECKS = "binding-checks"
internal const val SLOT_CHECKS = "slot-checks"
internal const val PROP_CHECKS = "prop-checks"
internal const val JS_IMPORTER = "js-importer-v2"
private const val DECLARATIONS = "declarations-v1"
private const val SUPPORT = "com.IceCreamQAQ.KVUE.gradle.KvueIdeSupport"
private const val BRIDGE = "com.IceCreamQAQ.KVUE.codegen.ide.IdeCodegenBridge"
private const val CORE = "com.IceCreamQAQ.KVUE.codegen.ComponentCodegen"
private val legacyFeatures = setOf(DECLARATIONS, JS_IMPORTER, BINDING_CHECKS, SLOT_CHECKS, PROP_CHECKS)

/** Only immutable copies owned by the IDE are kept in K2's virtual files. */
internal data class IdeDeclaration(
    val text: String,
    val fileName: String,
    val classifiers: Set<Name>,
    val callables: Set<Name>,
    val bindings: Map<String, String>,
    val slots: Map<String, Map<String, String>>,
) {
    companion object {
        fun from(response: Any?): IdeDeclaration {
            val data = response as Map<*, *>
            fun names(key: String) = (data[key] as List<*>).map { Name.identifier(it as String) }.toSet()
            fun strings(map: Any?) = (map as Map<*, *>).entries.associate { it.key as String to it.value as String }
            val slots = (data["slots"] as Map<*, *>).entries.associate { it.key as String to strings(it.value) }
            return IdeDeclaration(data["source"] as String, data["file"] as String, names("classifiers"), names("callables"),
                strings(data["bindings"]), slots)
        }

        fun bundled(model: ComponentModel) = from(IdeCodegenBridge.declarations(model))
    }
}

internal inline fun <T> withCodegenFallback(fallback: (String) -> T, action: () -> T): T = try {
    action()
} catch (error: Throwable) {
    val cause = if (error is InvocationTargetException) error.targetException else error
    when (cause) {
        is CancellationException, is ProcessCanceledException -> throw cause
        is Exception, is LinkageError, is AssertionError -> fallback("${cause.javaClass.simpleName}: ${cause.message.orEmpty().take(300)}")
        else -> throw cause
    }
}

internal data class PluginSupport(val version: String, val features: Set<String>)

/** Only call for a trusted Gradle import. The IDE never applies Plugin<Project>. */
internal fun pluginSupport(jar: Path): PluginSupport {
    val version = JarFile(jar.toFile()).use { zip ->
        check(zip.getJarEntry("META-INF/gradle-plugins/com.icecreamqaq.kvue.properties") != null) { "Not a KVUE Gradle plugin" }
        val entry = checkNotNull(zip.getJarEntry("com/IceCreamQAQ/KVUE/gradle/version.properties"))
        zip.getInputStream(entry).use { Properties().apply { load(it) }.getProperty("version") }
    }
    URLClassLoader(arrayOf(jar.toUri().toURL()), ClassLoader.getPlatformClassLoader()).use { loader ->
        if (version == "0.0.1" && loader.findResource(SUPPORT.replace('.', '/') + ".class") == null) {
            return PluginSupport(version, legacyFeatures)
        }
        val api = loader.loadClass(SUPPORT)
        check(api.getMethod("protocolVersion").invoke(null) == 1) { "Incompatible KVUE Gradle plugin IDE protocol" }
        val features = (api.getMethod("capabilities").invoke(null) as Array<*>).map { it as String }.toSet()
        return PluginSupport(version, features)
    }
}

private class ProjectLoader(files: List<Path>, val legacy: Boolean) :
    URLClassLoader(files.map { it.toUri().toURL() }.toTypedArray(), getPlatformClassLoader()) {

    // Published 0.0.1 predates the bridge. Define just the adapter against its
    // own core and KotlinPoet. Never give the project the IDE loader as parent.
    override fun findClass(name: String): Class<*> {
        if (legacy && (name == BRIDGE || name.startsWith("$BRIDGE\$") || name == BRIDGE+"Kt")) {
            val bytes = requireNotNull(IdeCodegenBridge::class.java.getResourceAsStream("/" + name.replace('.', '/') + ".class"))
                .use { it.readBytes() }
            return defineClass(name, bytes, 0, bytes.size)
        }
        return super.findClass(name)
    }
}

internal class ProjectGenerator private constructor(
    private val loader: ProjectLoader,
    private val generate: Method,
    val fingerprint: String,
    val plugin: PluginSupport,
    val diagnostics: KvueDiagnostics,
) : Closeable {
    val legacy: Boolean get() = loader.legacy

    fun declarations(model: ComponentModel): IdeDeclaration {
        val request = IdeCodegenBridge.request(model)
        return IdeDeclaration.from(generate.invoke(null, request))
    }

    override fun close() {
        diagnostics.retire()
        loader.close()
    }

    companion object {
        fun load(target: KvueTarget, fingerprint: String): ProjectGenerator {
            val support = pluginSupport(Path.of(target.plugin))
            require(DECLARATIONS in support.features) { "Gradle plugin lacks $DECLARATIONS" }
            val files = target.classpath.map { Path.of(it).toRealPath() }
            val (legacy, hasDiagnostics) = JarFile(files.first().toFile()).use { jar ->
                check(jar.getJarEntry(CORE.replace('.', '/') + ".class") != null) { "Missing ComponentCodegen" }
                val diagnosticName = IdeDiagnosticBridge::class.java.name.replace('.', '/') + ".class"
                (jar.getJarEntry(BRIDGE.replace('.', '/') + ".class") == null) to (jar.getJarEntry(diagnosticName) != null)
            }
            require(!legacy || target.version == "0.0.1") { "No supported bridge for KVUE ${target.version}" }
            val loader = ProjectLoader(files, legacy)
            try {
                val api = loader.loadClass(BRIDGE)
                check(api.getMethod("protocolVersion").invoke(null) == IdeCodegenBridge.protocolVersion()) {
                    "Incompatible KVUE codegen protocol"
                }
                return ProjectGenerator(loader, api.getMethod("generateDeclarations", Map::class.java), fingerprint, support,
                    KvueDiagnostics.load(loader, hasDiagnostics))
            } catch (failure: Throwable) {
                loader.close()
                throw failure
            }
        }
    }
}

internal data class TargetGenerator(val target: KvueTarget, val generator: ProjectGenerator?, val problem: String) {
    val enabledChecks = if (target.compilerEnabled) generator?.plugin?.features ?: legacyFeatures else emptySet()
    val status: String get() = "${target.id} · " + if (generator == null) "bundled generator ($problem)" else
        "Gradle plugin ${generator.plugin.version} · project generator ${target.version} " +
            (if (generator.legacy) "(0.0.1 adapter)" else "(bridge v1)") +
            (if (target.diagnosticsVersion.isEmpty()) "" else " · kvue-diagnostics-core ${target.diagnosticsVersion}") +
            " · IR ${if (target.compilerEnabled) "on" else "off"}"
}

/** Owned by one project's serial background collector. No loaders survive its cancellation. */
internal class GeneratorPool : Closeable {
    private val loaded = mutableMapOf<String, ProjectGenerator>()
    private var revision: Long? = null
    private var current = emptyMap<KvueTarget, TargetGenerator>()

    fun refresh(targets: List<KvueTarget>, stamp: Long): Map<KvueTarget, TargetGenerator> {
        if (revision == stamp && targets.toSet() == current.keys) return current
        val hashes = mutableMapOf<Path, String>()
        val keep = mutableSetOf<String>()
        current = targets.associateWith { target ->
            withCodegenFallback({ reason -> TargetGenerator(target, null, reason) }) {
                check(target.problem.isEmpty()) { target.problem }
                check(target.classpath.isNotEmpty()) { "Missing codegen classpath" }
                val key = (listOf(target.plugin) + target.classpath).joinToString("|", prefix = target.version + "|") { file ->
                    val path = Path.of(file)
                    check(path.isAbsolute && file.endsWith(".jar") && Files.isRegularFile(path)) { "Not a resolved JAR: $file" }
                    hashes.getOrPut(path) {
                        val digest = MessageDigest.getInstance("SHA-256")
                        Files.newInputStream(path).use { stream ->
                            val buf = ByteArray(65536)
                            while (true) {
                                val n = stream.read(buf)
                                if (n == -1) break
                                digest.update(buf, 0, n)
                            }
                        }
                        "$path@${java.util.HexFormat.of().formatHex(digest.digest())}"
                    }
                }
                val generator = loaded.getOrPut(key) { ProjectGenerator.load(target, key) }
                keep += key
                TargetGenerator(target, generator, "")
            }
        }
        val expired = loaded.keys - keep
        expired.forEach { loaded.remove(it)?.close() }
        revision = stamp
        return current
    }

    override fun close() {
        loaded.values.forEach { it.close() }
        loaded.clear()
        current = emptyMap()
        revision = null
    }
}
