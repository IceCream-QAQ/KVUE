package com.IceCreamQAQ.KVUE.compiler

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.URLClassLoader
import java.util.jar.JarFile
import kotlin.test.*

class BindingCompilerTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun compilerLoadsRulesFromASeparateJar() {
        val rules = "com/IceCreamQAQ/KVUE/diagnostics/"
        JarFile(System.getProperty("kvue.compiler.jar")).use { plugin ->
            assertFalse(plugin.entries().asSequence().any { it.name.startsWith(rules) })
        }
        JarFile(System.getProperty("kvue.diagnostics.jar")).use { library ->
            assertNotNull(library.getJarEntry(rules + "CallDiagnostics.class"))
            assertNotNull(library.getJarEntry(rules + "ComponentDiagnostics.class"))
        }
    }

    @Test fun bindsLocalsMembersDelegatesNullableValuesAndNamedProps() {
        val result = compile("""
            class State {
                var text = "initial"
                var delegated by Delegate("delegate")
                fun bindPrivate(): () -> Unit {
                    var local = "local"
                    Input(vModel = local)
                    update!!("changed")
                    check(local == "changed")
                    Input(vModel = delegated)
                    update!!("delegated changed")
                    check(delegated == "delegated changed")
                    return { Input(vModel = text) }
                }
            }
            fun runTest(): String {
                val state = State()
                state.bindPrivate()()
                check(read == "initial")
                update!!("member changed")
                check(state.text == "member changed")
                var nullable: String? = null
                NullableInput(bindModelValue = nullable)
                check(nullableRead == null)
                nullableUpdate!!("set")
                check(nullable == "set")
                nullableUpdate!!(null)
                check(nullable == null)
                var shown = false
                NamedInput(bindVisible = shown)
                boolUpdate!!(true)
                check(shown)
                var broad: Any = true
                BroadInput(vModel = broad)
                broadUpdate!!(false)
                check(broad == false)
                var rest: Any? = null
                VariadicInput(vModel = rest)
                restUpdate!!(arrayOf(true, "extra"))
                check(rest == true)
                var localDelegate by Delegate("local delegate")
                Input(vModel = localDelegate)
                update!!("local delegate changed")
                check(localDelegate == "local delegate changed")
                if (nullable != null) { Input(vModel = nullable) }
                return "OK"
            }
        """)
        assertEquals(ExitCode.OK, result.exit, result.messages)
        assertEquals("OK", result.run())
    }

    @Test fun booleanModelsConvertOnlyTheUpdateAndPreserveTheReceiver() {
        val result = compile("""
            class State { var enabled by Delegate(true) }
            val state = State()
            var reads = 0
            fun receiver(): State { reads++; return state }
            fun runTest(): String {
                BroadInput(vModel = receiver().enabled)
                check(reads == 1 && broadRead == true)
                broadUpdate!!(0)
                check(!state.enabled)
                broadUpdate!!("false")
                check(state.enabled && reads == 1)
                var local by Delegate(false)
                BroadInput(bindModelValue = local)
                check(broadRead == false)
                broadUpdate!!(2)
                check(local)
                broadUpdate!!("")
                check(!local)
                VariadicInput(vModel = local)
                restUpdate!!(arrayOf(1, false))
                check(local)
                restUpdate!!(arrayOf(null, true))
                check(!local)
                return "OK"
            }
        """)
        assertEquals(ExitCode.OK, result.exit, result.messages)
        assertEquals("OK", result.run())
    }

    @Test fun checksJsDomainsBeforeValuesAreWidenedAndChecksEveryBranch() {
        val declarations = """
            fun input(@JsDomain("string", "number") value: Any,
                      @JsDomain("=solid", "=quiet") variant: String, type: String? = null) {}
        """
        val valid = compile(declarations + """
            fun sample(flag: Boolean) {
                input(2.0, if (flag) "quiet" else "solid")
                input(variant = "solid", value = "text")
                val solid = "solid"
                val choice = if (flag) solid else "quiet"
                input(2, choice)
                val kind = "password"
                input(variant = solid, value = 1, type = kind)
            }
        """)
        assertEquals(ExitCode.OK, valid.exit, valid.messages)
        val invalid = compile(declarations + """
            fun sample(flag: Boolean) { input(false, if (flag) "solid" else "typo") }
        """)
        assertEquals(ExitCode.COMPILATION_ERROR, invalid.exit, invalid.messages)
        assertTrue("'value' requires one of string, number" in invalid.messages, invalid.messages)
        assertTrue("'variant' requires one of solid, quiet" in invalid.messages, invalid.messages)
        val wrongType = compile(declarations + """
            fun sample() { input(2, "quiet", type = 42) }
        """)
        assertEquals(ExitCode.COMPILATION_ERROR, wrongType.exit, wrongType.messages)
        assertTrue("String" in wrongType.messages, wrongType.messages)
    }

    @Test fun preservesArgumentOrderAndEvaluatesReceiversOnce() {
        val result = compile("""
            val trace = mutableListOf<String>()
            class State {
                var value: String = "start"
                    get() { trace += "get"; return field }
                    set(value) { trace += "set"; field = value }
            }
            val state = State()
            fun receiver(): State { trace += "receiver"; return state }
            fun label(): String { trace += "label"; return "label" }
            fun runTest(): String {
                Input(vModel = receiver().value, label = label())
                check(trace == listOf("receiver", "get", "label")) { trace.toString() }
                update!!("next")
                check(trace == listOf("receiver", "get", "label", "set")) { trace.toString() }
                trace.clear()
                Input(label = label(), vModel = receiver().value)
                check(trace == listOf("label", "receiver", "get")) { trace.toString() }
                return "OK"
            }
        """)
        assertEquals(ExitCode.OK, result.exit, result.messages)
        assertEquals("OK", result.run())
    }

    @Test fun rejectsReadOnlyInaccessibleAndInvalidTargetsAndConflicts() {
        for ((source, diagnostic) in listOf(
            "val immutable = \"x\"; Input(vModel = immutable)" to "read-only",
            "Input(vModel = \"literal\")" to "writable",
            "Input(vModel = makeValue())" to "writable",
            "val box = PrivateSetter(); Input(vModel = box.value)" to "not accessible",
            "var value = \"x\"; Input(modelValue = value, vModel = value)" to "cannot be combined",
            "var value = \"x\"; Input(bindModelValue = value, vModel = value)" to "only one binding alias",
            "var count = 1; WrongUpdate(vModel = count)" to "cannot be assigned",
            "var text = \"x\"; BroadInput(vModel = text)" to "cannot be assigned",
            "var text = \"x\"; VariadicInput(vModel = text)" to "cannot be assigned",
            "var flag: Boolean? = null; BroadInput(vModel = flag)" to "cannot be assigned",
            "val flag = true; BroadInput(vModel = flag)" to "read-only",
            "var flag = true; BroadInput(vModel = flag, onUpdateModelValue = {})" to "cannot be combined",
            "RequiredInput()" to "Required prop",
        )) {
            val result = compile("""
                class PrivateSetter { var value = "x"; private set }
                fun makeValue() = "x"
                fun runTest() { $source }
            """)
            assertEquals(ExitCode.COMPILATION_ERROR, result.exit, result.messages)
            assertTrue(result.messages.contains("KVUE:") && result.messages.contains(diagnostic), result.messages)
        }
    }

    @Test fun reportsTheSameCallDiagnosticsAsTheEditor() {
        val source = checkNotNull(javaClass.getResourceAsStream("/InvalidCalls.kt")).bufferedReader().use { it.readText() }
        val result = compile(source)
        assertEquals(ExitCode.COMPILATION_ERROR, result.exit, result.messages)
        val expected = source.lines().filter { "// EXPECT " in it }.map { "KVUE: " + it.substringAfter("// EXPECT ") }
        assertTrue(expected.isNotEmpty())
        for (message in expected) assertTrue(message in result.messages, result.messages)
        assertEquals(expected.size, result.messages.lines().count { "KVUE:" in it }, result.messages)
    }

    @Test fun requiredControlledPropsAcceptEitherExplicitValueOrBinding() {
        val result = compile("""
            fun runTest(): String {
                var value = "bound"
                RequiredInput(vModel = value)
                check(read == "bound")
                update!!("updated")
                check(value == "updated")
                RequiredInput(modelValue = "explicit")
                check(read == "explicit")
                return "OK"
            }
        """)
        assertEquals(ExitCode.OK, result.exit, result.messages)
        assertEquals("OK", result.run())
    }

    @Test fun respectsInternalSettersAcrossModulesAndFriendModules() {
        val library = compile("class InternalState { var value = \"value\"; internal set }")
        assertEquals(ExitCode.OK, library.exit, library.messages)
        val source = "fun runTest() { val state = InternalState(); Input(vModel = state.value) }"
        val denied = compile(source, listOf(library.output))
        assertEquals(ExitCode.COMPILATION_ERROR, denied.exit, denied.messages)
        assertTrue("not accessible" in denied.messages, denied.messages)
        val direct = compile("fun runTest() { InternalState().value = \"assigned\" }", listOf(library.output), arrayOf("-Xfriend-paths=${library.output.absolutePath}"))
        assertEquals(ExitCode.OK, direct.exit, direct.messages)
        val friend = compile(source, listOf(library.output), arrayOf("-Xfriend-paths=${library.output.absolutePath}"))
        assertEquals(ExitCode.OK, friend.exit, friend.messages)
    }

    @Test fun preservesSuperSetterDispatchAndNestedProtectedAccess() {
        val result = compile("""
            open class Base {
                open var value = "base"
                    protected set
            }
            class Derived : Base() {
                var overrideWrites = 0
                override var value = "derived"
                    set(value) { overrideWrites++; field = value }
                fun bindSuper() {
                    Input(vModel = super.value)
                    update!!("base updated")
                    check(super.value == "base updated")
                    check(overrideWrites == 0)
                }
            }
            class Nested : Base() {
                inner class Editor {
                    fun bind() { Input(vModel = this@Nested.value) }
                }
            }
            fun runTest(): String {
                Derived().bindSuper()
                val nested = Nested()
                nested.Editor().bind()
                update!!("nested updated")
                check(nested.value == "nested updated")
                return "OK"
            }
        """)
        assertEquals(ExitCode.OK, result.exit, result.messages)
        assertEquals("OK", result.run())
    }

    private data class Result(val exit: ExitCode, val messages: String, val output: java.io.File) {
        fun run(): Any? = URLClassLoader(arrayOf(output.toURI().toURL()), BindingCompilerTest::class.java.classLoader).use {
            it.loadClass("SampleKt").getMethod("runTest").invoke(null)
        }
    }

    private fun compile(source: String, libraries: List<java.io.File> = emptyList(), options: Array<String> = emptyArray()): Result {
        val dir = temporary.newFolder()
        val annotation = dir.resolve("Annotations.kt").apply { writeText("""
            package com.IceCreamQAQ.KVUE.annotation
            @Target(AnnotationTarget.VALUE_PARAMETER)
            @Retention(AnnotationRetention.BINARY)
            annotation class VBind(val prop: String, val event: String, val variadic: Boolean = false, val nativeDom: Boolean = false)
            @Target(AnnotationTarget.VALUE_PARAMETER)
            @Retention(AnnotationRetention.BINARY)
            annotation class JsDomain(vararg val allowed: String)
            @Target(AnnotationTarget.VALUE_PARAMETER)
            @Retention(AnnotationRetention.BINARY)
            annotation class RequiredBindingProp
        """.trimIndent()) }
        val runtime = dir.resolve("Runtime.kt").apply { writeText("""
            package com.IceCreamQAQ.KVUE
            sealed interface OptionalProp<out T> {
                data object Omitted: OptionalProp<Nothing>
                data class Value<T>(val value: T): OptionalProp<T>
            }
            fun <T> provided(value: T): OptionalProp<T> = OptionalProp.Value(value)
            fun bindingUpdateValue(arguments: Array<Any?>): Any? = arguments.first()
            // Stand-in for the JS runtime helper. Browser tests exercise JS coercion itself.
            fun bindingBooleanValue(value: Any?): Boolean = value != null && value != false && value != 0 && value != ""
        """.trimIndent()) }
        val sample = dir.resolve("Sample.kt").apply { writeText("""
            import com.IceCreamQAQ.KVUE.annotation.*
            var read: String? = null
            var update: ((String) -> Unit)? = null
            var nullableRead: String? = null
            var nullableUpdate: ((String?) -> Unit)? = null
            var boolUpdate: ((Boolean) -> Unit)? = null
            var broadRead: Any? = null
            var broadUpdate: ((Any) -> Unit)? = null
            var restUpdate: ((Array<Any?>) -> Unit)? = null
            class Delegate<T>(var value: T) {
                operator fun getValue(owner: Any?, prop: kotlin.reflect.KProperty<*>): T = value
                operator fun setValue(owner: Any?, prop: kotlin.reflect.KProperty<*>, value: T) { this.value = value }
            }
            fun Input(modelValue: String? = null, onUpdateModelValue: ((String) -> Unit)? = null,
                label: String = "", @VBind("modelValue", "onUpdateModelValue") bindModelValue: String? = null,
                @VBind("modelValue", "onUpdateModelValue") vModel: String? = null) { read = modelValue; update = onUpdateModelValue }
            fun NullableInput(modelValue: com.IceCreamQAQ.KVUE.OptionalProp<String?> = com.IceCreamQAQ.KVUE.OptionalProp.Omitted, onUpdateModelValue: ((String?) -> Unit)? = null,
                @VBind("modelValue", "onUpdateModelValue") bindModelValue: String? = null) {
                nullableRead = (modelValue as com.IceCreamQAQ.KVUE.OptionalProp.Value).value; nullableUpdate = onUpdateModelValue
            }
            fun NamedInput(visible: Boolean = false, onUpdateVisible: ((Boolean) -> Unit)? = null,
                @VBind("visible", "onUpdateVisible") bindVisible: Boolean = false) { boolUpdate = onUpdateVisible }
            fun BroadInput(modelValue: Any? = null, onUpdateModelValue: ((Any) -> Unit)? = null,
                @VBind("modelValue", "onUpdateModelValue") bindModelValue: Any? = null,
                @VBind("modelValue", "onUpdateModelValue") vModel: Any? = null) {
                broadRead = modelValue
                broadUpdate = onUpdateModelValue
            }
            fun VariadicInput(modelValue: Any? = null, onUpdateModelValue: ((Array<Any?>) -> Unit)? = null,
                @VBind("modelValue", "onUpdateModelValue", variadic = true) vModel: Any? = null) { restUpdate = onUpdateModelValue }
            fun WrongUpdate(modelValue: Int = 0, onUpdateModelValue: ((String) -> Unit)? = null,
                @VBind("modelValue", "onUpdateModelValue") vModel: Int = 0) {}
            fun RequiredInput(@RequiredBindingProp modelValue: String = error("required"), onUpdateModelValue: ((String) -> Unit)? = null,
                @VBind("modelValue", "onUpdateModelValue") vModel: String = "") { read = modelValue; update = onUpdateModelValue }
            $source
        """.trimIndent()) }
        val output = dir.resolve("classes")
        val messages = ByteArrayOutputStream()
        val stdlib = kotlin.Unit::class.java.protectionDomain.codeSource.location.toURI().path
        val classpath = (listOf(stdlib) + libraries.map { it.absolutePath }).joinToString(java.io.File.pathSeparator)
        val exit = K2JVMCompiler().exec(PrintStream(messages), "-no-stdlib", "-no-reflect", "-jvm-target", "21", "-classpath", classpath, *options,
            "-Xplugin=${System.getProperty("kvue.compiler.jar")}", "-Xplugin=${System.getProperty("kvue.diagnostics.jar")}",
            "-d", output.absolutePath,
            annotation.absolutePath, runtime.absolutePath, sample.absolutePath)
        return Result(exit, messages.toString(Charsets.UTF_8), output)
    }
}
