@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class,
    org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt::class)

package com.IceCreamQAQ.KVUE.idea

import com.google.gson.JsonParser
import com.intellij.facet.FacetManager
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.components.service
import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.roots.OrderRootType
import com.intellij.openapi.roots.LibraryOrderEntry
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.roots.impl.libraries.LibraryEx
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.psi.PsiDocumentManager
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.TestApplicationManager
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt
import org.jetbrains.kotlin.cli.common.arguments.K2JSCompilerArguments
import org.jetbrains.kotlin.idea.facet.KotlinFacetType
import org.jetbrains.kotlin.idea.facet.KotlinFacet
import org.jetbrains.kotlin.idea.base.platforms.KotlinJavaScriptLibraryKind
import org.jetbrains.kotlin.platform.js.JsPlatforms
import org.jetbrains.kotlin.psi.KtFile
import java.io.File
import java.nio.file.Path

/** No runtime source stubs: these are the same Kotlin/JS binaries the demo consumes. */
class KvueRuntimeResolveTest : LightJavaCodeInsightFixtureTestCase() {
    private var kotlinFacet: KotlinFacet? = null
    override fun getProjectDescriptor() = JAVA_21
    override fun getTempDirFixture() = TempDirTestFixtureImpl()

    override fun setUp() {
        TestApplicationManager.getInstance()
        ExtensionPointName.create<Any>("com.intellij.postStartupActivity").point.unregisterExtensions(
            { name, adapter -> !(name == "Z.Z.Z.Z.Z" && adapter.pluginDescriptor.pluginId.idString == "com.intellij.modules.ultimate") }, false,
        )
        super.setUp()
        val root = myFixture.tempDirFixture.findOrCreateDir("")
        PsiTestUtil.addContentRoot(module, root)
        PsiTestUtil.addSourceRoot(module, root)
        WriteAction.run<RuntimeException> {
            val manager = FacetManager.getInstance(module)
            val type = KotlinFacetType.INSTANCE
            val configuration = type.createDefaultConfiguration()
            configuration.settings.useProjectSettings = false
            configuration.settings.compilerArguments = K2JSCompilerArguments()
            configuration.settings.targetPlatform = JsPlatforms.defaultJsPlatform
            manager.createModifiableModel().apply {
                kotlinFacet = manager.createFacet(type, "Kotlin", configuration, null)
                addFacet(kotlinFacet!!)
                commit()
            }
        }
        for (property in listOf("kvue.test.js.stdlib", "kvue.test.js.dom", "kvue.test.runtime.klib", "kvue.test.kvui.klib")) {
            val library = File(System.getProperty(property))
            assertTrue("Missing test library: $library", library.isFile)
            VfsRootAccess.allowRootAccess(testRootDisposable, library.parent)
            PsiTestUtil.addLibrary(module, property, library.parent, library.name)
            val dependency = ModuleRootManager.getInstance(module).orderEntries.filterIsInstance<LibraryOrderEntry>()
                .single { it.libraryName == property }.library!!
            WriteAction.run<RuntimeException> {
                (dependency.modifiableModel as LibraryEx.ModifiableModelEx).apply {
                    kind = KotlinJavaScriptLibraryKind
                    getUrls(OrderRootType.CLASSES).forEach { removeRoot(it, OrderRootType.CLASSES) }
                    addRoot("jar://" + library.absolutePath.replace('\\', '/') + "!/", OrderRootType.CLASSES)
                    commit()
                }
            }
        }
    }

    override fun tearDown() {
        try {
            kotlinFacet?.let { facet ->
                WriteAction.run<RuntimeException> {
                    FacetManager.getInstance(module).createModifiableModel().apply { removeFacet(facet); commit() }
                }
            }
        } finally { super.tearDown() }
    }

    fun testExpectedIdeaBuild() {
        assertEquals(System.getProperty("kvue.test.idea.build"), ApplicationInfo.getInstance().build.asStringWithoutProductCode())
    }

    fun testK2SeesProjectGeneratedDeclarationsAfterLoaderIsClosed() {
        val file = myFixture.addFileToProject("demo/Field.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            @VueComponent
            class Field : Component() {
                @Prop private val modelValue by property("initial")
                @Emit(name = "update:modelValue") private val update: (String) -> Unit by event()
                override val body = RenderFun {}
            }
        """.trimIndent()) as KtFile
        myFixture.configureByText("Usage.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            var value = "initial"
            val body = RenderFun { Field(vModel = value) }
            val ref = FieldVue.ref()
        """.trimIndent())
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val service = project.service<KvueProjectService>()
        val root = file.virtualFile.parent.parent.path
        val target = codegenFixture(listOf(root))
        val inputs = allowAnalysisOnEdt {
            ReadAction.compute<KvueProjectService.Inputs, RuntimeException> { service.collect(ExternalSnapshot()) }
        }
        val scan = GeneratorPool().use { pool ->
            val profiles = pool.refresh(listOf(target), 1)
            val profile = profiles.getValue(target)
            assertNotNull(profile.problem, profile.generator)
            val rendered = service.generate(inputs, profiles, null)
            assertTrue(rendered.modules.values.any { it.fingerprint.contains(profile.generator!!.fingerprint) })
            rendered
        }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
        assertTrue(service.statusText().contains("project generator"))
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
    }

    fun testGradleSelectedDiagnosticsControlRealK2HighlightingAndComponentChecks() {
        val source = myFixture.addFileToProject("demo/ProjectRules.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            @VueComponent class Panel : Component() {
                @Prop private val title by property<String>()
                override val body = RenderFun {}
            }
        """.trimIndent()) as KtFile
        myFixture.configureFromExistingVirtualFile(source.virtualFile)
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val service = project.service<KvueProjectService>()
        val normal = codegenFixture(listOf(source.virtualFile.parent.parent.path))
        val temp = java.nio.file.Files.createTempDirectory("kvue-highlighting").toFile()
        try {
            GeneratorPool().use { pool ->
                fun sync(target: KvueTarget, revision: Long) {
                    val inputs = allowAnalysisOnEdt {
                        ReadAction.compute<KvueProjectService.Inputs, RuntimeException> { service.collect(ExternalSnapshot()) }
                    }
                    val profiles = pool.refresh(listOf(target), revision)
                    val scan = service.generate(inputs, profiles, null)
                    WriteAction.run<RuntimeException> { service.publish(scan) }
                }
                sync(normal.withDiagnosticFixture(temp), 1)
                assertTrue(service.statusText(), service.statusText().contains("Project rule for component"))
                val highlights = myFixture.doHighlighting(HighlightSeverity.WARNING)
                val custom = highlights.single { it.description == "Project rule for prop" }
                assertEquals(HighlightSeverity.WARNING, custom.severity)
                assertEquals("property<String>()", source.text.substring(custom.startOffset, custom.endOffset))
                assertFalse(highlights.any { it.description.orEmpty().contains("Optional prop") })
                sync(normal, 2)
                val normalErrors = myFixture.doHighlighting(HighlightSeverity.ERROR)
                assertTrue(normalErrors.toString(), normalErrors.any { "Optional prop 'title'" in it.description.orEmpty() })
                assertTrue(service.statusText(), service.statusText().contains("project diagnostics"))
                sync(normal.copy(compilerEnabled = false), 3)
                assertFalse(myFixture.doHighlighting(HighlightSeverity.WARNING).any {
                    "Optional prop" in it.description.orEmpty() || "Project rule" in it.description.orEmpty()
                })
            }
        } finally { temp.deleteRecursively() }
    }

    fun testRefValueAndStyleReceiversResolveFromRealRuntimeKlib() {
        myFixture.configureByText("RuntimeUsage.kt", """
            import com.IceCreamQAQ.KVUE.ComponentRef
            import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
            import com.IceCreamQAQ.KVUE.vdom.knode.css
            import com.IceCreamQAQ.KVUE.vdom.knode.style
            val reference = ComponentRef<String> { it.toString() }
            val value: String? = reference.value
            val delegated by reference
            fun node() = ElementNode("button")
                .css { +"counter-increment" }
                .style { this["fontWeight"] = "600" }
        """.trimIndent())
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
    }

    fun testInlineSlotsAndHtmlNamesResolveFromRealKlibs() {
        myFixture.addFileToProject("demo/Panel.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            @VueComponent
            @SlotNames("header", "footer")
            class Panel : Component() {
                @Emit private val close: () -> Unit by event()
                override val body = RenderFun { slot("header"); slot(); slot("footer") }
            }
        """.trimIndent())
        myFixture.configureByText("Slots.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            import com.IceCreamQAQ.KVUE.kvui.header
            import com.IceCreamQAQ.KVUE.kvui.text
            val form = RenderFun { text("reused") }
            val actions: RenderFun? = null
            val conditional = RenderFun {
                Panel {
                    slots.header(actions)
                    slots.footer(RenderFun {})
                    render(form)
                }
            }
            val sam = com.IceCreamQAQ.KVUE.vdom.ComponentContent<PanelVue.Content> {
                slot("header") { text("sam") }
                slots.footer { text("sam footer") }
            }
            val content = RenderFun {
                Panel {
                    slot("header") { text("title") }
                    header { text("actual HTML header") }
                    slots.footer { text("footer") }
                }.slot("extra") { text("extra") }.onClose {}
            }
        """.trimIndent())
        publishNativeComponents()
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
    }

    fun testInlineSlotsReportMisplacementAndSharedDefaultLocals() {
        myFixture.addFileToProject("demo/Panel.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            @VueComponent @SlotNames("header")
            class Panel : Component() { override val body = RenderFun {} }
        """.trimIndent())
        myFixture.configureByText("BadSlots.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            import com.IceCreamQAQ.KVUE.kvui.text
            val content = RenderFun {
                Panel {
                    val shared = "default local"
                    slots.header { text(shared) }
                }
                Panel { if (true) slot("header") { text("nested declaration") } }
            }
        """.trimIndent())
        publishNativeComponents()
        val descriptions = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }
        assertTrue(descriptions.toString(), descriptions.any { it.contains("Move shared declarations") })
        assertTrue(descriptions.toString(), descriptions.any { it.contains("Declare slots directly") })
    }

    fun testScopedReceiverTypesCompletionAndErrorsFromRealKlibs() {
        myFixture.addFileToProject("demo/Rows.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            data class Row(val name: String)
            interface Fields<T> { val row: T }
            @VueComponent class Rows : Component() {
                @Slot("item") interface Item : Fields<Row> {
                    val index: Int
                    val note: String?
                    @SlotProp("slotProps") val collision: String
                }
                override val body = RenderFun {}
            }
        """.trimIndent())
        myFixture.configureByText("ScopedUsage.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            import com.IceCreamQAQ.KVUE.vdom.SlotContent
            import com.IceCreamQAQ.KVUE.vdom.renderSlot
            import com.IceCreamQAQ.KVUE.kvui.*
            val forwarded = SlotContent<RowsVue.SlotScopes.item> { text(row.name) }
            val content = RenderFun {
                Rows {
                    slots.item {
                        renderSlot(forwarded)
                        val label: String = this.row.name
                        val position: Int = index
                        val optional: String? = note
                        text(collision)
                        div { text(label + position + optional) }
                    }
                    slot("unknown") { text(slotProps.extra as String) }
                }
            }
        """.trimIndent())
        publishNativeComponents()
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        myFixture.configureByText("ScopedCompletion.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            val completionContent = RenderFun { Rows { slots.item { this.<caret> } } }
        """.trimIndent())
        val names = myFixture.completeBasic().map { it.lookupString }
        assertTrue(names.toString(), names.containsAll(listOf("row", "index", "note", "slotProps")))
        myFixture.configureByText("ScopedErrors.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            val invalidContent = RenderFun { Rows { slots.item { val wrong: String = index } } }
        """.trimIndent())
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR)
        assertEquals(errors.toString(), 1, errors.size)
        val info = errors.single()
        val message = info.description.orEmpty()
        // 263 can give the diagnostic ID alone and highlight the initializer instead of '='.
        val highlighted = myFixture.file.text.substring(info.startOffset, info.endOffset)
        assertTrue(errors.toString(), message.contains("type mismatch", ignoreCase = true) ||
            (message.contains("INITIALIZER_TYPE_MISMATCH") && highlighted == "index"))
    }

    fun testImportedScopedReceiversUseTypesFromTheImporterReport() {
        val caller = myFixture.configureByText("ImportedSlot.kt", """
            import widgets.Rows
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            import com.IceCreamQAQ.KVUE.kvui.text
            val content = RenderFun { Rows { slots.default {
                val number: Double = index
                val selectedOrMissing: Boolean? = selected
                text((row.name as String) + number + selectedOrMissing)
            } } }
        """.trimIndent()) as KtFile
        val report = JsonParser.parseString("""
            {"schemaVersion":2,"components":[{"package":"widgets","name":"Rows","module":"widgets","exportName":"Rows",
              "props":[],"events":[],"slots":["default"],"scopedSlots":[{"name":"default","properties":[
                {"name":"row","memberName":"row","kotlin":"dynamic"},{"name":"index","memberName":"index","kotlin":"Double"},
                {"name":"selected","memberName":"selected","kotlin":"Boolean?"}]}]}],
              "schemas":[{"package":"widgets","name":"Rows","text":"package widgets\ninterface Rows"}]}
        """.trimIndent()).asJsonObject
        val root = Path.of(caller.virtualFile.parent.path)
        val imports = ExternalSnapshot(listOf(ExternalLibrary(root.resolve("kvue.components.json"), listOf(root), ExternalComponents.parse(report))))
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt { ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan(imports) } }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
    }

    fun testImportedArrayProjectionFactoryAndSlotsShareTheComponentTypeVariable() {
        val caller = myFixture.configureByText("ImportedGeneric.kt", """
            import widgets.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            val content = RenderFun {
                val entry = PickerEntry("first", ariaLabel2 = "raw", ariaLabel = "camel")
                var current = "current"
                Picker(entries = arrayOf(entry), vModel = current) {
                    slots.item {
                        val label: String = this.entry.value
                        val raw: String? = this.entry.ariaLabel2
                        val camel: String? = this.entry.ariaLabel
                    }
                }.onUpdateModelValue { val updated: String = it }
            }
        """.trimIndent()) as KtFile
        val report = JsonParser.parseString("""
            {"schemaVersion":2,"components":[{"package":"widgets","name":"Picker","module":"widgets","exportName":"Picker",
              "typeParameters":["T"],"records":[{"name":"PickerEntry"}],
              "props":[{"name":"entries","memberName":"entries","kotlin":"Array<out PickerEntry<T>>","required":true,"variadic":false},
                       {"name":"modelValue","memberName":"modelValue","kotlin":"T","required":true,"variadic":false}],
              "events":[{"name":"update:modelValue","memberName":"emitUpdateModelValue","arguments":["T"],"variadic":false}],
              "slots":["item"],"scopedSlots":[{"name":"item","properties":[
                {"name":"entry","memberName":"entry","kotlin":"PickerEntry<T>"}]}]}],
              "schemas":[{"package":"widgets","name":"Picker","text":"package widgets\ninterface Picker<T>\nexternal interface PickerEntry<T> {\nval value: T\n@kotlin.js.JsName(\"aria-label\") val ariaLabel2: String?\nval ariaLabel: String?\n}\nfun <T> PickerEntry(value: T, ariaLabel2: String? = null, ariaLabel: String? = null): PickerEntry<T> = TODO()"}]}
        """.trimIndent()).asJsonObject
        val root = Path.of(caller.virtualFile.parent.path)
        val imports = ExternalSnapshot(listOf(ExternalLibrary(root.resolve("kvue.components.json"), listOf(root), ExternalComponents.parse(report))))
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt { ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan(imports) } }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))

        myFixture.configureByText("InvalidRecord.kt", """
            import widgets.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            val invalid = RenderFun {
                Picker(entries = arrayOf(PickerEntry(42)), modelValue = 42) {
                    slots.item { this.entry.misspelled }
                }
            }
        """.trimIndent())
        val error = myFixture.doHighlighting(HighlightSeverity.ERROR).single()
        assertEquals("misspelled", myFixture.file.text.substring(error.startOffset, error.endOffset))
    }

    fun testJsSchemaGenericsAlsoResolveWhenWrittenInKotlin() {
        myFixture.addFileToProject("widgets/Choice.kt", """
            package widgets
            import com.IceCreamQAQ.KVUE.annotation.*
            @JsComponent(module = "widgets")
            interface Choice<T> {
                @Prop(required = true) val options: Array<out T>
                @Prop(listener = true) val onSelect: (T) -> Unit
                @Slot("item") interface Item<T> { val value: T }
            }
        """.trimIndent())
        myFixture.configureByText("ChoiceUsage.kt", """
            import widgets.Choice
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            val content = RenderFun {
                Choice(options = arrayOf("hello")) {
                    slots.item { val text: String = value }
                }.onSelect { val selected: String = it }
            }
        """.trimIndent())
        publishNativeComponents()
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
    }

    fun testCallDiagnosticsMatchTheCompilerIncludingMalformedBindings() {
        val fixture = checkNotNull(javaClass.getResourceAsStream("/diagnostics/InvalidCalls.kt"))
            .bufferedReader().use { it.readText() }
        val source = "import com.IceCreamQAQ.KVUE.annotation.*\n" + fixture
        myFixture.configureByText("InvalidCalls.kt", source)
        val expected = source.lines().filter { "// EXPECT " in it }.map { "KVUE: " + it.substringAfter("// EXPECT ") }
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR)
        assertTrue(expected.isNotEmpty())
        assertEquals(expected.sorted(), errors.map { it.description.orEmpty() }.sorted())
        for (issue in errors) {
            val line = source.substring(issue.startOffset).substringBefore('\n')
            assertEquals(issue.description, "KVUE: " + line.substringAfter("// EXPECT "))
        }
    }

    fun testProvidedLocalChoicesAreCheckedAtTheArgument() {
        val source = """
            import com.IceCreamQAQ.KVUE.*
            import com.IceCreamQAQ.KVUE.annotation.JsDomain
            fun button(@JsDomain("=primary", "=secondary") variant: OptionalProp<String?>) {}
            fun use(active: Boolean) {
                val primary = "primary"
                val choice = if (active) primary else "secondary"
                button(provided(primary))
                button(provided(choice))
                val bad = when { active -> choice; else -> "unknown" }
                button(provided(bad))
            }
        """.trimIndent()
        myFixture.configureByText("LocalChoices.kt", source)
        val error = myFixture.doHighlighting(HighlightSeverity.ERROR).single()
        assertEquals("KVUE: 'variant' requires one of primary, secondary.", error.description)
        assertEquals("provided(bad)", source.substring(error.startOffset, error.endOffset))
    }

    fun testBooleanModelAllowsWideUpdatesButStillChecksTheTarget() {
        myFixture.configureByText("BooleanModel.kt", """
            import com.IceCreamQAQ.KVUE.*
            import com.IceCreamQAQ.KVUE.annotation.*
            fun switch(modelValue: Any? = null, onUpdateModelValue: ((Any) -> Unit)? = null,
                @JsDomain("string", "number", "boolean") @VBind("modelValue", "onUpdateModelValue") vModel: Any? = null,
                @VBind("modelValue", "onUpdateModelValue") bindModelValue: Any? = null) {}
            fun use() {
                var enabled by ref(true)
                val state = ref(false)
                switch(vModel = enabled)
                switch(bindModelValue = state.value)
                val fixed by ref(true)
                switch(vModel = fixed)
                var nullable: Boolean? = null
                switch(vModel = nullable)
            }
        """.trimIndent())
        val issues = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }
        assertEquals(issues.toString(), 2, issues.size)
        assertTrue(issues.toString(), issues.any { "'fixed' is read-only" in it })
        assertTrue(issues.toString(), issues.any { "cannot be assigned to 'nullable'" in it })
    }

    fun testJsDomainsAndUnsafeUpdateDiagnostics() {
        myFixture.configureByText("Unsafe.kt", """
            import com.IceCreamQAQ.KVUE.annotation.*
            fun input(@JsDomain("string", "number") width: Any,
                @JsDomain("=solid", "=quiet") variant: String,
                type: String? = null, autocomplete: String? = null,
                modelValue: Any? = null, update: ((Any) -> Unit)? = null,
                @VBind("modelValue", "update") vModel: Any? = null) {}
            fun usage() {
                var current = "ok"
                val hint = "current-password"
                input(42.0, "solid", type = "password", autocomplete = hint)
                input(42.0, "solid", type = 42)
                input(42.0, if (current.isEmpty()) "quiet" else "solid")
                input(false, "typo", vModel = current)
            }
        """.trimIndent())
        val highlights = myFixture.doHighlighting(HighlightSeverity.ERROR)
        val issues = highlights.map { it.description.orEmpty() }
        assertEquals(issues.toString(), 4, issues.size)
        // K2 may report only the diagnostic ID. Verify the offending expression.
        val number = myFixture.file.text.indexOf("type = 42") + "type = ".length
        assertTrue(issues.toString(), highlights.any { number in it.startOffset until it.endOffset })
        assertTrue(issues.toString(), issues.any { "width" in it && "requires" in it })
        assertTrue(issues.toString(), issues.any { "variant" in it && "requires" in it })
        assertTrue(issues.toString(), issues.any { "cannot be assigned" in it })
    }

    fun testSlotDeclarationsNestedInElementsAreNotComponentOutlets() {
        myFixture.addFileToProject("demo/Panel.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            @VueComponent @SlotNames("header")
            class Panel : Component() { override val body = RenderFun {} }
        """.trimIndent())
        myFixture.configureByText("Host.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            import com.IceCreamQAQ.KVUE.kvui.div
            import com.IceCreamQAQ.KVUE.kvui.text
            class Host : Component() {
                override val body = RenderFun {
                    Panel {
                        slot("header") { text("declared") }
                        slot("footer")
                        slot("empty", fallback = RenderFun { text("fallback") })
                        div { slot("header") { text("misplaced") } }
                    }
                    div { slot("item", mapOf("row" to 1)) }
                    div { slot("item", props = mapOf("row" to 1), fallback = RenderFun { text("empty row") }) }
                }
            }
        """.trimIndent())
        publishNativeComponents()
        // Inside a component, the nested block must not silently become an outlet with lambda props.
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR)
        assertEquals(errors.toString(), 1, errors.size)
        val info = errors.single()
        val message = info.description.orEmpty()
        val source = myFixture.file.text
        val misplaced = source.indexOf("slot(", source.indexOf("div {"))
        assertTrue(errors.toString(), message.contains("declares a slot for a child component") ||
            (message.contains("DEPRECATION_ERROR") && info.startOffset == misplaced))
    }

    fun testOptionalPropsWithoutDefaultsAreReported() {
        myFixture.configureByText("Props.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.Prop
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            class Card : Component() {
                @Prop private val title by property<String>()
                @Prop(name = "note-text") private val note by property<String?>()
                @Prop(required = true) private val id by property<String>()
                @Prop private val count by property(0)
                @Prop private val subtitle by property<String?>(null)
                private val plain by property<String>()
                override val body = RenderFun {}
            }
        """.trimIndent())
        val descriptions = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }
        assertEquals(descriptions.toString(), 2, descriptions.size)
        assertTrue(descriptions.toString(), descriptions.any { it.contains("Optional prop 'title' has no default value") })
        assertTrue(descriptions.toString(), descriptions.any { it.contains("Optional prop 'note' has no default value") })
    }

    fun testSlotNamespaceCompletionDoesNotOfferHtmlElements() {
        myFixture.addFileToProject("demo/Panel.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            @VueComponent @SlotNames("header", "footer")
            class Panel : Component() { override val body = RenderFun {} }
        """.trimIndent())
        myFixture.configureByText("SlotCompletion.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            import com.IceCreamQAQ.KVUE.kvui.*
            val content = RenderFun { Panel { slots.<caret> } }
        """.trimIndent())
        publishNativeComponents()
        val names = myFixture.completeBasic().map { it.lookupString }
        assertTrue(names.toString(), "header" in names)
        assertTrue(names.toString(), "footer" in names)
        assertFalse(names.toString(), "div" in names)
    }

    private fun publishNativeComponents() {
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt { ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan(ExternalSnapshot()) } }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
    }

    fun testNativeAndImportedChainsUseRealRuntimeTypesBeforeKsp() {
        myFixture.addFileToProject("demo/Greeting.kt", """
            package demo
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            @VueComponent class Greeting : Component() {
                @Expose fun greet(value: String) {}
                @Emit private val reset: () -> Unit by event()
                override val body = RenderFun {}
            }
        """.trimIndent())
        val caller = myFixture.configureByText("Playground.kt", """
            package demo
            import widgets.Input
            import widgets.InputVue
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.vdom.RenderFun
            import com.IceCreamQAQ.KVUE.vdom.knode.css
            import com.IceCreamQAQ.KVUE.vdom.knode.style
            class Playground : Component() {
                private val input = InputVue.ref()
                private val greeting = GreetingVue.ref()
                override val body = RenderFun {
                    Input().ref(input)
                        .css { +"counter-increment" }
                        .style { this["fontWeight"] = "600" }
                        .onClick { input.value?.focus(); greeting.value?.greet("KVUE") }
                    Greeting().ref(greeting).onReset {}
                }
            }
        """.trimIndent()) as KtFile
        val report = JsonParser.parseString("""
            {"schemaVersion":2,"components":[{"package":"widgets","name":"Input","module":"widgets","exportName":"Input",
              "props":[],"events":[{"name":"click","memberName":"emitClick","arguments":[],"variadic":false}],
              "methods":[{"name":"focus","memberName":"focus","parameters":[],"returns":"Unit","variadic":false}]}],
              "schemas":[{"package":"widgets","name":"Input","text":"package widgets\ninterface Input"}]}
        """.trimIndent()).asJsonObject
        val root = Path.of(caller.virtualFile.parent.path)
        val imports = ExternalSnapshot(listOf(ExternalLibrary(root.resolve("kvue.components.json"), listOf(root), ExternalComponents.parse(report))))
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt { ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan(imports) } }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        assertNull(myFixture.tempDirFixture.getFile("build/generated"))
    }
}
