package com.IceCreamQAQ.KVUE.idea

import com.IceCreamQAQ.KVUE.codegen.*
import com.IceCreamQAQ.KVUE.codegen.ide.DiagnosticSeverity
import com.IceCreamQAQ.KVUE.codegen.ide.EditorFacts
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.STRING
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream

internal fun codegenFixture(roots: List<String> = emptyList()): KvueTarget {
    val classpath = System.getProperty("kvue.test.codegen.cp").split(File.pathSeparator)
        .sortedByDescending { File(it).name.startsWith("kvue-codegen-core-") }
    return KvueTarget("test :js/main", roots, System.getProperty("kvue.plugin.version"), classpath,
        System.getProperty("kvue.test.gradle.jar"))
}

/** A separate Java-only implementation, compiled outside the IDE/test classpath. */
internal fun KvueTarget.withDiagnosticFixture(directory: File, protocol: Int = 1): KvueTarget {
    val name = "com/IceCreamQAQ/KVUE/codegen/ide/IdeDiagnosticBridge.class"
    val fixture = File(System.getProperty("kvue.test.diagnosticFixture"), name)
    val file = directory.resolve("core-$protocol.jar")
    JarFile(classpath.first()).use { jar ->
        JarOutputStream(file.outputStream()).use { out ->
            for (entry in jar.entries()) {
                if (entry.isDirectory || entry.name == name) continue
                out.putNextEntry(JarEntry(entry.name))
                jar.getInputStream(entry).use { it.copyTo(out) }
                out.closeEntry()
            }
            out.putNextEntry(JarEntry(name))
            fixture.inputStream().use { it.copyTo(out) }
            out.closeEntry()
            if (protocol != 1) {
                out.putNextEntry(JarEntry("incompatible-protocol"))
                out.closeEntry()
            }
        }
    }
    return copy(id = "fixture-$protocol", version = "fixture-$protocol", classpath = listOf(file.path) + classpath.drop(1))
}

class ProjectCodegenTest {
    private val model = ComponentModel(ClassName("sample", "Field"),
        listOf(PropModel("modelValue","modelValue",STRING,false,true)),
        listOf(EventModel("change","update:modelValue",listOf(STRING))), slotNames=listOf("header"))

    @Test fun isolatedAndLegacyGeneratorsProduceCompleteDeclarations() {
        val normal = codegenFixture().copy(diagnosticsVersion = "rules-fixture")
        assertEquals(1, normal.classpath.count { File(it).name.startsWith("kvue-diagnostics-core-") })
        val temp = Files.createTempDirectory("kvue-generators").toFile()
        try {
            // The 0.0.1 ABI has the model and generator but no protocol entry point.
            val legacy = temp.resolve("legacy.jar")
            JarFile(normal.classpath.first()).use { jar ->
                JarOutputStream(legacy.outputStream()).use { out ->
                    for (entry in jar.entries()) {
                        if (entry.isDirectory || entry.name.contains("/codegen/ide/")) continue
                        out.putNextEntry(JarEntry(entry.name))
                        jar.getInputStream(entry).use { it.copyTo(out) }
                        out.closeEntry()
                    }
                }
            }
            val old = normal.copy(id="old", version="0.0.1", diagnosticsVersion="", classpath=listOf(legacy.path)+normal.classpath.drop(1))
            val shared = normal.copy(id="second",compilerEnabled=false)
            val unsupported = old.copy(id="unsupported", version="99.0")
            val broken = old.copy(id="missing",classpath=listOf(temp.resolve("missing.jar").path))
            GeneratorPool().use { pool ->
                val targets = pool.refresh(listOf(normal,old,shared,unsupported,broken),1)
                val live = targets.getValue(normal)
                val compat = targets.getValue(old)
                assertNotNull(live.problem, live.generator)
                assertTrue(live.status, live.status.contains("kvue-diagnostics-core rules-fixture"))
                assertNotNull(compat.problem, compat.generator)
                assertFalse(live.generator!!.legacy)
                assertTrue(compat.generator!!.legacy)
                assertTrue(compat.generator.diagnostics.status.contains("bundled diagnostics"))
                assertTrue(live.generator.diagnostics.status.contains("project diagnostics"))
                val prop = EditorFacts.prop("title", false, "com.IceCreamQAQ.KVUE.Component.property", 0, 0)
                assertEquals("OPTIONAL_PROP_DEFAULT", compat.generator.diagnostics.evaluate(prop).single().code)
                assertEquals("OPTIONAL_PROP_DEFAULT", live.generator.diagnostics.evaluate(prop).single().code)
                assertTrue(live.generator.diagnostics.status.contains("project diagnostics"))
                assertNotSame(compat.generator,live.generator)
                assertSame(live.generator, targets.getValue(shared).generator)
                assertTrue(BINDING_CHECKS in live.enabledChecks)
                assertTrue(targets.getValue(shared).enabledChecks.isEmpty())
                assertNull(targets.getValue(unsupported).generator)
                assertNull(targets.getValue(broken).generator)
                for (component in listOf(model, model.copy(jsImport = JsImportModel("demo","Field")))) {
                    val expected = IdeDeclaration.bundled(component)
                    assertEquals(expected,live.generator.declarations(component))
                    assertEquals(expected,compat.generator.declarations(component))
                }
                assertSame(live.generator, pool.refresh(listOf(normal),2).getValue(normal).generator)
                assertTrue(pool.refresh(emptyList(),3).isEmpty())
                assertNotSame(live.generator,pool.refresh(listOf(normal),4).getValue(normal).generator)
            }
        } finally { temp.deleteRecursively() }
    }

    @Test fun diagnosticsStayWithTheirSourceRootAndFailIndependentlyOfGeneration() {
        val temp = Files.createTempDirectory("kvue-rules").toFile()
        try {
            val normal = codegenFixture(listOf(temp.path))
            val fixture = normal.withDiagnosticFixture(temp).copy(roots = listOf(temp.resolve("demo").path))
            val disabled = fixture.copy(id = "disabled", roots = listOf(temp.resolve("demo/test").path), compilerEnabled = false)
            val unsupported = normal.withDiagnosticFixture(temp, 99).copy(roots = listOf(temp.resolve("unsupported").path))
            GeneratorPool().use { pool ->
                val profiles = pool.refresh(listOf(normal, fixture, disabled, unsupported), 1)
                val state = KvueProjectService.IntegrationState(profiles)
                fun rules(file: String) = state.diagnosticsFor(temp.resolve(file).toPath(), PROP_CHECKS)
                fun prop(name: String) = EditorFacts.prop(name, false, "com.IceCreamQAQ.KVUE.Component.property", 0, 0)
                val custom = checkNotNull(rules("demo/Example.kt"))
                assertEquals("OPTIONAL_PROP_DEFAULT", rules("Other.kt")!!.evaluate(prop("field")).single().code)
                assertNull(rules("demo/test/Other.kt"))
                val issue = custom.evaluate(prop("field")).single()
                assertEquals("Project rule for prop", issue.message)
                assertEquals(DiagnosticSeverity.WARNING, issue.severity)
                assertThrows(java.util.concurrent.CancellationException::class.java) { custom.evaluate(prop("cancel")) }
                assertEquals("FIXTURE", custom.evaluate(prop("field")).single().code)
                val incompatible = checkNotNull(rules("unsupported/Example.kt"))
                assertTrue(incompatible.status, incompatible.status.contains("Incompatible"))
                assertEquals("OPTIONAL_PROP_DEFAULT", incompatible.evaluate(prop("field")).single().code)
                assertEquals(IdeDeclaration.bundled(model), profiles.getValue(unsupported).generator!!.declarations(model))
                // An invalid anchor invalidates only this project's diagnostics, never its declarations.
                assertEquals("OPTIONAL_PROP_DEFAULT", custom.evaluate(prop("broken")).single().code)
                assertTrue(custom.status, custom.status.contains("Invalid diagnostic anchor"))
                assertEquals(IdeDeclaration.bundled(model), profiles.getValue(fixture).generator!!.declarations(model))
                val live = checkNotNull(rules("Other.kt"))
                pool.refresh(emptyList(), 2)
                assertTrue(live.status, live.status.contains("closed"))
                assertEquals("OPTIONAL_PROP_DEFAULT", live.evaluate(prop("field")).single().code)
            }
        } finally { temp.deleteRecursively() }
    }

    @Test fun moduleOwnershipUsesPathsNotStringPrefixes() {
        val root = File("build/test-sources").absoluteFile
        val main = codegenFixture(listOf(root.path))
        val test = main.copy(id="test",roots=listOf(root.resolve("test").path))
        val index = TargetIndex(listOf(main,test))
        fun owners(vararg paths: String) = index.candidates(paths.map { root.resolve(it).toPath() })
        assertEquals(setOf(main), owners("testFixtures/Foo.kt"))
        assertEquals(setOf(test), owners("test/Foo.kt"))
        assertEquals(setOf(main,test), owners("test/Foo.kt","main/App.kt"))
        assertTrue(owners("../other/B.kt").isEmpty())
    }
}
