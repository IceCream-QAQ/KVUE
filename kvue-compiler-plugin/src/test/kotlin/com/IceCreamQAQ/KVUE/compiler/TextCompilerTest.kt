package com.IceCreamQAQ.KVUE.compiler

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.URLClassLoader
import kotlin.test.assertEquals

class TextCompilerTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun lowersOnlyDirectTextStatementsAndKeepsReadsLazy() {
        runSample("""
            val group = RenderGroup()
            var label = "before"
            var reads = 0
            with(group) {
                span { text(label) }
                span(title = label) { text((++reads).toString() + label) }
                for (item in listOf("a", "b")) span { text(item) }
                label = "after"
            }
            check(bare == 3 && attributed == 1 && reads == 0)
            check(group.render() == listOf("span:after", "before:1after", "span:a", "span:b"))
            check(group.render()[1] == "before:2after")
            check(reads == 2)
        """)
    }

    @Test fun skipsChainedNodesMixedBodiesAndExpressionsThatNeedTheOriginalReceiver() {
        runSample("""
            val group = RenderGroup()
            val other = RenderGroup()
            val stored = RenderFun { text("stored") }
            with(group) {
                val node = span { text("assigned") }
                node.title = "saved"
                span { text("chained") }.title = "chain"
                span { text("one"); text("two") }
                span { text(this.label) }
                span { text(run { this@span.label }) }
                span { other.text("outer") }
                span(content = stored)
                span(attributes = mapOf("title" to "data")) { text("map") }
                custom { text("custom") }
                span { text(if (label.isEmpty()) return@span else "return") }
            }
            check(bare == 0 && attributed == 0)
            check(group.render() == listOf("saved:assigned", "chain:chained", "span:onetwo",
                "span:scope", "span:scope", "span:", "span:stored", "data:map", "custom:custom", "span:return"))
            check(other.label == "scope" && other.value == "outer")
        """)
    }

    @Test fun missingRuntimeHelpersLeaveTheDslUsable() {
        runSample("""
            val group = RenderGroup()
            with(group) {
                span { text("first") }
                span(title = "second") { text("value") }
            }
            check(group.render() == listOf("span:first", "second:value"))
        """, helpers = false)
    }

    // Compiler-level probes distinguish actual lowering from a correct but unoptimized render.
    private fun runSample(source: String, helpers: Boolean = true) {
        val directory = temporary.newFolder()
        fun file(name: String, code: String) = directory.resolve(name).apply { writeText(code.trimIndent()) }
        val render = file("Render.kt", """
            package com.IceCreamQAQ.KVUE.vdom
            class RenderGroup {
                val label = "scope"
                var value = ""
                val pending = mutableListOf<() -> String>()
                fun render() = pending.map { it() }
            }
            fun interface RenderFun { operator fun RenderGroup.invoke() }
        """)
        val node = file("Node.kt", """
            package com.IceCreamQAQ.KVUE.vdom.knode
            import com.IceCreamQAQ.KVUE.vdom.*
            class ElementNode(var title: String)
            var bare = 0
            var attributed = 0
        """ + if (!helpers) "" else """
            fun textElementProp(props: Any?, name: String, value: Any?): Any? {
                check(name == "title")
                return value ?: props
            }
            fun emitTextElement(group: RenderGroup, tag: String, props: Any?, read: () -> String) {
                if (props == null) bare++ else attributed++
                group.pending += { (props ?: tag).toString() + ":" + read() }
            }
        """)
        val tags = file("Tags.kt", """
            package com.IceCreamQAQ.KVUE.kvui
            import com.IceCreamQAQ.KVUE.vdom.*
            import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
            annotation class NativeTextTag(vararg val keys: String)
            fun RenderGroup.text(s: String) { value += s }
            @NativeTextTag("title", "")
            fun RenderGroup.span(title: String? = null, attributes: Map<String, String> = emptyMap(), content: RenderFun): ElementNode {
                val node = ElementNode(title ?: attributes["title"] ?: "span")
                pending += {
                    val scope = RenderGroup()
                    with(content) { scope.invoke() }
                    node.title + ":" + scope.value
                }
                return node
            }
            fun RenderGroup.custom(content: RenderFun) = span("custom", content = content)
        """)
        val sample = file("Sample.kt", """
            import com.IceCreamQAQ.KVUE.vdom.*
            import com.IceCreamQAQ.KVUE.vdom.knode.*
            import com.IceCreamQAQ.KVUE.kvui.*
            fun runTest() {
                $source
            }
        """)
        val output = directory.resolve("classes")
        val messages = ByteArrayOutputStream()
        val stdlib = Unit::class.java.protectionDomain.codeSource.location.toURI().path
        val exit = K2JVMCompiler().exec(PrintStream(messages), "-no-stdlib", "-no-reflect", "-jvm-target", "21",
            "-classpath", stdlib, "-Xverify-ir=error",
            "-Xplugin=${System.getProperty("kvue.compiler.jar")}", "-Xplugin=${System.getProperty("kvue.diagnostics.jar")}",
            "-d", output.absolutePath, render.absolutePath, node.absolutePath, tags.absolutePath, sample.absolutePath)
        assertEquals(ExitCode.OK, exit, messages.toString(Charsets.UTF_8))
        URLClassLoader(arrayOf(output.toURI().toURL()), javaClass.classLoader).use {
            it.loadClass("SampleKt").getMethod("runTest").invoke(null)
        }
    }
}
