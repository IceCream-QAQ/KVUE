@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class, org.jetbrains.kotlin.analysis.api.KaSpiExtensionPoint::class,
    org.jetbrains.kotlin.analysis.api.permissions.KaAllowAnalysisOnEdt::class)

package com.IceCreamQAQ.KVUE.idea

import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementPresentation
import com.intellij.codeInsight.navigation.actions.GotoDeclarationAction
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.openapi.roots.ModuleRootModificationUtil
import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.pom.Navigatable
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.TestApplicationManager
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.facet.FacetManager
import org.jetbrains.kotlin.idea.facet.KotlinFacetType
import org.jetbrains.kotlin.platform.js.JsPlatforms
import org.jetbrains.kotlin.cli.common.arguments.K2JSCompilerArguments
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.permissions.allowAnalysisOnEdt
import org.jetbrains.kotlin.analysis.api.projectStructure.KaModuleProvider
import org.jetbrains.kotlin.analysis.api.resolve.extensions.KaResolveExtensionProvider
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.psi.*
import java.io.File
import java.nio.file.Path

class KvueResolveTest : LightJavaCodeInsightFixtureTestCase() {
    override fun getProjectDescriptor() = JAVA_21
    override fun getTempDirFixture() = TempDirTestFixtureImpl()

    override fun setUp() {
        TestApplicationManager.getInstance()
        // IU 262.10968.63's flat unit-test classpath resolves this obfuscated
        // product startup implementation to an interface. It is unrelated to
        // Kotlin/KVUE; isolate only that broken test-host contribution.
        // This API's predicate is a KEEP filter.
        ExtensionPointName.create<Any>("com.intellij.postStartupActivity").point.unregisterExtensions(
            { name, adapter -> !(name == "Z.Z.Z.Z.Z" && adapter.pluginDescriptor.pluginId.idString == "com.intellij.modules.ultimate") }, false,
        )
        super.setUp()
        val sourceRoot = myFixture.tempDirFixture.findOrCreateDir("")
        PsiTestUtil.addContentRoot(module, sourceRoot)
        PsiTestUtil.addSourceRoot(module, sourceRoot)
        val stdlib = File(System.getProperty("kvue.test.stdlib"))
        PsiTestUtil.addLibrary(module, "kotlin-stdlib", stdlib.parent, stdlib.name)
        myFixture.addFileToProject("com/IceCreamQAQ/KVUE/Annotations.kt", """
            package com.IceCreamQAQ.KVUE.annotation
            annotation class VueComponent
            annotation class JsComponent(val module: String, val exportName: String = "default", val hasInstance: Boolean = true)
            annotation class Prop(val required: Boolean = false, val name: String = "", val variadic: Boolean = false)
            annotation class Emit(val name: String = "", val variadic: Boolean = false)
            annotation class Expose(val name: String = "", val variadic: Boolean = false)
            annotation class JsOptional
            annotation class SlotNames(vararg val value: String)
            annotation class Slot(val name: String)
            annotation class SlotProp(val name: String)
            annotation class SlotDeclaration(val name: String = "")
            @Target(AnnotationTarget.VALUE_PARAMETER)
            annotation class VBind(val prop: String, val event: String, val variadic: Boolean = false)
            @Target(AnnotationTarget.VALUE_PARAMETER)
            annotation class RequiredBindingProp
        """.trimIndent())
        myFixture.addFileToProject("com/IceCreamQAQ/KVUE/Runtime.kt", """
            package com.IceCreamQAQ.KVUE
            import kotlin.reflect.KProperty
            open class Component {
                protected fun <T> property(value: T): Delegate<T> = Delegate()
                protected fun <T> property(): Delegate<T> = Delegate()
                protected fun <T> ref(value: T): Delegate<T> = Delegate()
                protected fun <F> event(): Delegate<F> = Delegate()
            }
            class Delegate<T> {
                operator fun getValue(owner: Any?, property: KProperty<*>): T = error("test")
                operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {}
            }
            class ComponentDefinition<T>
            class JsComponentDefinition
            class ComponentRef<T> { val value: T? = null }
            open class ComponentInstance(instance: Any?)
            sealed interface OptionalProp<out T> { data object Omitted : OptionalProp<Nothing> }
            fun <T> omittedBinding(): T = error("test")
            fun <T> requiredBindingProp(name: String): T = error("test")
        """.trimIndent())
        myFixture.addFileToProject("com/IceCreamQAQ/KVUE/Render.kt", """
            package com.IceCreamQAQ.KVUE.vdom
            open class RenderGroup
            open class SlotScope(props: Any?) : RenderGroup()
            fun interface SlotContent<in S : SlotScope> { fun S.render() }
            fun interface RenderFun : SlotContent<SlotScope> {
                fun RenderGroup.render()
                override fun SlotScope.render() { (this as RenderGroup).render() }
            }
            open class ComponentContentScope : RenderGroup() {
                @com.IceCreamQAQ.KVUE.annotation.SlotDeclaration fun slot(name: String, content: SlotContent<SlotScope>) {}
                @com.IceCreamQAQ.KVUE.annotation.SlotDeclaration fun <S : SlotScope> slot(name: String, factory: (Any?) -> S, content: SlotContent<S>) {}
            }
            fun interface ComponentContent<in S : ComponentContentScope> { fun S.render() }
        """.trimIndent())
        myFixture.addFileToProject("com/IceCreamQAQ/KVUE/Element.kt", """
            package com.IceCreamQAQ.KVUE.vdom.knode
            open class ElementNode(definition: Any? = null) {
                open fun slot(name: String, renderFun: com.IceCreamQAQ.KVUE.vdom.SlotContent<com.IceCreamQAQ.KVUE.vdom.SlotScope>): ElementNode = this
                open fun <S : com.IceCreamQAQ.KVUE.vdom.SlotScope> slot(name: String, factory: (Any?) -> S, content: com.IceCreamQAQ.KVUE.vdom.SlotContent<S>): ElementNode = this
            }
            fun <N : ElementNode> N.style(block: () -> Unit): N = this
        """.trimIndent())
        assertTrue(KaResolveExtensionProvider.EP_NAME.getExtensionList(project).any { it is KvueResolveExtensionProvider })
        assertTrue(ExtensionPointName.create<com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler>("com.intellij.gotoDeclarationHandler")
            .extensionList.any { it is KvueGotoDeclarationHandler })
    }

    fun testOnlyImportedKjsModulesDelegateDeclarationsAndDiagnostics() {
        val source = component()
        myFixture.addFileToProject("kotlin.json", """{"name":"sample"}""")
        val service = project.service<KvueProjectService>()
        fun containsCounter() = allowAnalysisOnEdt {
            ReadAction.compute<Boolean, RuntimeException> {
                service.collect(ExternalSnapshot()).modules.values.any { inputs ->
                    inputs.components.any { it.model.className.canonicalName == "sample.Counter" }
                }
            }
        }
        // Merely having a config file or a generated directory is insufficient.
        assertTrue(containsCounter())
        val generated = myFixture.tempDirFixture.findOrCreateDir(".kjs-idea/kotlin")
        PsiTestUtil.addSourceRoot(module, generated)
        try {
            assertTrue(containsCounter())
            ModuleRootModificationUtil.addModuleLibrary(module, "kjs / kvue-runtime-js", emptyList(), emptyList())
            assertTrue(service.managedByKjs(source))
            assertFalse(containsCounter())
            assertNull(service.diagnosticsFor(source,"prop"))
        } finally {
            PsiTestUtil.removeSourceRoot(module, generated)
        }
        assertFalse(service.managedByKjs(source))
        assertTrue(containsCounter())
    }

    fun testCrossPackageCallResolvesBeforeKspRuns() {
        component()
        val caller = myFixture.configureByText("Usage.kt", """
            package usage
            import sample.Counter
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() { Counter(step = 2, onChanged = { value, label -> println(label + value) }) }
        """.trimIndent()) as KtFile
        refresh()
        val target = resolveCall(caller)
        assertEquals("Counter", target.name)
        assertEquals(listOf("step", "onChanged", "key", "content"), target.valueParameters.map { it.name })
        assertTrue(target.valueParameters.first().typeReference!!.text.contains("Int?"))
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        assertNull(myFixture.tempDirFixture.getFile("build/generated/ksp"))
    }

    fun testChainedEventsAndPublicInstanceResolveBeforeKsp() {
        myFixture.addFileToProject("sample/Controller.kt", """
            package sample
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            @VueComponent class Controller : Component() {
                @Emit private val changed: (Int) -> Unit by event()
                @Expose fun reset(value: Int): String = value.toString()
                @Expose var count: Int = 0
            }
        """.trimIndent())
        myFixture.configureByText("ChainUsage.kt", """
            package usage
            import sample.Controller
            import sample.ControllerVue
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            import com.IceCreamQAQ.KVUE.vdom.knode.style
            val child = ControllerVue.ref()
            fun RenderGroup.page() {
                Controller().onChanged { value -> println(value + 1) }
                    .style {}.ref(child).onChanged {}
                val text: String? = child.value?.reset(2)
                child.value?.count = 3
            }
        """.trimIndent())
        refresh()
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("reset(2)") + 2)
        val target = gotoTargets().single()
        assertEquals("reset", (target as KtNamedFunction).name)
        assertEquals("Controller.kt", target.containingFile.name)
    }

    fun testWrongEventsAndInstanceRefTypesAreRejected() {
        component()
        myFixture.addFileToProject("sample/Other.kt", """
            package sample
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.VueComponent
            @VueComponent class Other : Component()
        """.trimIndent())
        myFixture.configureByText("WrongChain.kt", """
            package usage
            import sample.Counter
            import sample.OtherVue
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() {
                Counter().onMissing {}
                Counter().onChanged { value: String, label: String -> }
                Counter().ref(OtherVue.ref())
            }
        """.trimIndent())
        refresh()
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR)
        assertTrue(errors.toString(), errors.size >= 3)
    }

    fun testBindingAliasesResolveAndWritableTargetsHaveNoErrors() {
        bindingComponent()
        myFixture.configureByText("BindingUsage.kt", """
            package usage
            import sample.ModelInput
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            class State { var value = "before" }
            class PrivateState : com.IceCreamQAQ.KVUE.Component() {
                private var value by ref("before")
                fun RenderGroup.render() { ModelInput(vModel = value) }
            }
            fun RenderGroup.page() {
                var local = "before"
                val state = State()
                ModelInput(vModel = local)
                ModelInput(bindModelValue = state.value)
            }
        """.trimIndent())
        refresh()
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
    }

    fun testBindingTargetsAreMarkedReadOnlyInaccessibleOrInvalid() {
        bindingComponent()
        myFixture.configureByText("InvalidBindings.kt", """
            package usage
            import sample.ModelInput
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            class State { var value = "before"; private set }
            fun RenderGroup.page() {
                val readOnly = "before"
                val state = State()
                ModelInput(vModel = readOnly)
                ModelInput(vModel = state.value)
                ModelInput(vModel = "literal")
            }
        """.trimIndent())
        refresh()
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }
        assertTrue(errors.toString(), errors.any { "read-only" in it })
        assertTrue(errors.toString(), errors.any { "not accessible" in it })
        assertTrue(errors.toString(), errors.any { "writable variable or property" in it })
    }

    fun testBindingConflictsAndMissingRequiredPropAreMarked() {
        bindingComponent(required = true)
        myFixture.configureByText("ConflictingBindings.kt", """
            package usage
            import sample.ModelInput
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() {
                var value = "before"
                ModelInput()
                ModelInput(vModel = value, bindModelValue = value)
                ModelInput(modelValue = "explicit", vModel = value)
            }
        """.trimIndent())
        refresh()
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR).map { it.description.orEmpty() }
        assertTrue(errors.toString(), errors.any { "Required prop" in it })
        assertTrue(errors.toString(), errors.any { "one binding alias" in it })
        assertTrue(errors.toString(), errors.any { "cannot be combined" in it })
    }

    private fun bindingComponent(required: Boolean = false) {
        myFixture.addFileToProject("sample/ModelInput.kt", """
            package sample
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            @VueComponent
            class ModelInput : Component() {
                @Prop(required = $required) private val modelValue by property("")
                @Emit(name = "update:modelValue") private val changed: (String) -> Unit by event()
            }
        """.trimIndent())
    }

    fun testCompletionOffersTheGeneratedExtensionAndImportsIt() {
        component()
        myFixture.configureByText("Usage.kt", """
            package usage
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() { Coun<caret> }
        """.trimIndent())
        refresh()
        val items = myFixture.complete(CompletionType.BASIC, 2).orEmpty()
        val extension = items.firstOrNull { item ->
            val presentation = LookupElementPresentation()
            item.renderElement(presentation)
            item.lookupString == "Counter" && presentation.tailText.orEmpty().contains("step")
        }
        assertNotNull("Generated extension missing from completion: ${items.map { it.lookupString }}", extension)
        myFixture.lookup.currentItem = extension
        myFixture.finishLookup('\n')
        assertTrue(myFixture.file.text.contains("import sample.Counter"))
    }

    fun testUnsavedPropChangesReplaceTheSignatureAndShadowOnlyMatchingBuildOutput() {
        val source = component()
        val stale = myFixture.addFileToProject("build/generated/ksp/js/jsMain/kotlin/sample/CounterKVueGenerated.kt", """
            package sample
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.Counter(stale: Boolean) = Unit
        """.trimIndent())
        val original = stale.text
        val caller = myFixture.configureByText("Usage.kt", """
            package usage
            import sample.Counter
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() { Counter(step = 2) }
        """.trimIndent()) as KtFile
        refresh()
        assertEquals("step", resolveCall(caller).valueParameters.first().name)
        WriteCommandAction.runWriteCommandAction(project) {
            val document = PsiDocumentManager.getInstance(project).getDocument(source)!!
            document.setText(document.text.replace("step by property(1)", "amount by property(\"one\")"))
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        refresh()
        val errors = myFixture.doHighlighting(HighlightSeverity.ERROR)
        assertTrue(errors.toString(), errors.any {
            val message = it.description.orEmpty()
            val range = caller.text.substring(it.startOffset, it.endOffset)
            message.contains("step") || (message.contains("NAMED_PARAMETER_NOT_FOUND") && range == "step")
        })
        WriteCommandAction.runWriteCommandAction(project) {
            val document = PsiDocumentManager.getInstance(project).getDocument(caller)!!
            document.setText(document.text.replace("Counter(step = 2)", "Counter(amount = \"updated\")"))
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        assertEquals("amount", resolveCall(caller).valueParameters.first().name)
        assertTrue(resolveCall(caller).valueParameters.first().typeReference!!.text.contains("String?"))
        assertEquals(original, stale.text)
        val owner = ReadAction.compute<org.jetbrains.kotlin.analysis.api.projectStructure.KaModule, RuntimeException> { KaModuleProvider.getModule(project, caller, null) }
        val extensions = KaResolveExtensionProvider.EP_NAME.getExtensionList(project).flatMap { it.provideExtensionsFor(owner) }
        assertTrue(extensions.any { it.getShadowedScope().contains(stale.virtualFile) })
        WriteCommandAction.runWriteCommandAction(project) { source.delete() }
        refresh()
        val remaining = allowAnalysisOnEdt { ReadAction.compute<Any?, RuntimeException> {
            PsiTreeUtil.findChildrenOfType(caller, KtCallExpression::class.java).single { it.calleeExpression?.text == "Counter" }
                .calleeExpression!!.mainReference?.resolve()
        } }
        assertNull("A deleted component must not reappear from stale KSP output", remaining)
        assertEquals(original, stale.text)
    }

    fun testInvalidComponentRulesDoNotHideValidSiblings() {
        val source = checkNotNull(javaClass.getResourceAsStream("/diagnostics/InvalidComponents.kt"))
            .bufferedReader().use { it.readText() }
        myFixture.addFileToProject("sample/diagnostics/InvalidComponents.kt", source)
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt {
            ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan(ExternalSnapshot()) }
        }
        val issues = scan.diagnostics.joinToString("\n")
        val expected = source.lines().filter { "// EXPECT " in it }.map { it.substringAfter("// EXPECT ") }
        assertTrue(expected.isNotEmpty())
        assertEquals(issues, expected.sorted(), scan.diagnostics.map { it.substringAfter(": ") }.sorted())
        assertEquals(listOf("GoodKVueGenerated.kt"), scan.modules.values.flatMap { it.files.map { file -> file.getFileName() } })
    }

    fun testInheritedGenericPropsAndTypeAliasesAreResolvedSemantically() {
        val source = myFixture.addFileToProject("sample/Inherited.kt", """
            package sample
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            typealias Message = String?
            typealias Handler = (Int, String) -> Unit
            abstract class Base<T> : Component() { @Prop(required = true) private val value by property<T>() }
            @VueComponent class Inherited : Base<String>() {
                @Prop private val note: Message by property(null)
                @Emit(name = "update:modelValue") private val changed: Handler by event()
            }
        """.trimIndent()) as KtFile
        val model = allowAnalysisOnEdt { ReadAction.compute<EditorComponent?, RuntimeException> {
            KotlinComponentReader.read(source.declarations.filterIsInstance<KtClass>().last())
        } }!!.model
        assertEquals("kotlin.String", model.props.first().type.toString())
        assertTrue(model.props.first().required)
        assertTrue(model.props.single { it.name == "note" }.nullable)
        assertEquals("onUpdateModelValue", model.events.single().parameterName)
        assertEquals(listOf("kotlin.Int", "kotlin.String"), model.events.single().arguments.map { it.toString() })
    }

    fun testExternalAnalysisCreatesSchemaAndDslWithoutGeneratedFiles() {
        val caller = myFixture.configureByText("Usage.kt", """
            package usage
            import widgets.Widget
            import widgets.WidgetVue
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            val child = WidgetVue.ref()
            fun RenderGroup.page() {
                Widget(title = "hello", onChanged = { value, label -> println(label + value) })
                    .onChanged { value, label -> println(label + value) }.ref(child)
                child.value?.focus()
                child.value?.clear()
                val label: String? = child.value?.label
            }
        """.trimIndent()) as KtFile
        val report = JsonParser.parseString("""
            {"schemaVersion":2,"components":[{"package":"widgets","name":"Widget","module":"widgets","exportName":"Widget",
              "props":[{"name":"title","memberName":"title","kotlin":"String","required":true,"variadic":false},
                       {"name":"note","memberName":"note","kotlin":"String?","required":false,"variadic":false}],
              "events":[{"name":"changed","memberName":"emitChanged","arguments":["Double","String"],"variadic":false}],
              "methods":[{"name":"focus","memberName":"focus","parameters":[],"returns":"Unit","variadic":false},
                         {"name":"clear","memberName":"clear","parameters":[{"name":"value","kotlin":"String?","optional":true}],"returns":"Unit","variadic":false}],
              "exposedProperties":[{"name":"label","memberName":"label","kotlin":"String","mutable":false}]}],"schemas":[]}
        """.trimIndent()).asJsonObject
        val schema = JsonObject().apply {
            addProperty("package", "widgets")
            addProperty("name", "Widget")
            addProperty("text", """
                package widgets
                import com.IceCreamQAQ.KVUE.annotation.*
                @JsComponent(module = "widgets", exportName = "Widget") interface Widget {
                    @Prop(required = true) val title: String
                    @Prop val note: String?
                    @Emit(name = "changed") val emitChanged: (Double, String) -> Unit
                }
            """.trimIndent())
        }
        report.getAsJsonArray("schemas").add(schema)
        val sourceRoot = Path.of(caller.virtualFile.parent.path)
        val external = ExternalSnapshot(listOf(ExternalLibrary(sourceRoot.resolve("kvue.components.json"), listOf(sourceRoot), ExternalComponents.parse(report))))
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt { ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan(external) } }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
        val function = resolveCall(caller, "Widget")
        assertEquals(listOf("title", "note", "onChanged", "key", "content"), function.valueParameters.map { it.name })
        assertTrue(function.valueParameters[1].typeReference!!.text.contains("OptionalProp<String?>"))
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        assertNull(myFixture.tempDirFixture.getFile("build/generated"))
    }

    fun testCtrlClickNavigatesToDeclarationWithCrLfAndUtf16Columns() {
        val declaration = myFixture.addFileToProject("node_modules/widgets/actual.d.ts",
            "// header\r\n/*😀*/ export declare const ActualWidget: { render(): unknown };\r\n")
        val caller = navigationCaller()
        publishNavigation(caller, declaration)
        val target = gotoTargets().single()
        val expected = declaration.text.indexOf("ActualWidget")
        assertEquals(declaration.virtualFile, target.containingFile.virtualFile)
        assertEquals(expected, target.textOffset)
        assertEquals("ActualWidget", target.text)
        (target as Navigatable).navigate(true)
        val editor = FileEditorManager.getInstance(project).selectedTextEditor!!
        assertEquals(declaration.virtualFile, FileDocumentManager.getInstance().getFile(editor.document))
        assertEquals(expected, editor.caretModel.offset)
    }

    fun testJsNavigationTracksUnsavedEditsBeforeTheDeclaration() {
        val declaration = myFixture.addFileToProject("node_modules/widgets/actual.mjs",
            "// source\nexport const ActualWidget = { render() {} };\n")
        val caller = navigationCaller()
        publishNavigation(caller, declaration)
        val target = gotoTargets().single()
        val oldOffset = target.textOffset
        val document = PsiDocumentManager.getInstance(project).getDocument(declaration)!!
        val prefix = "// inserted without rerunning the analyzer\n"
        WriteCommandAction.runWriteCommandAction(project) { document.insertString(0, prefix) }
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        assertEquals(oldOffset + prefix.length, target.textOffset)
        assertEquals("ActualWidget", target.text)
        assertEquals(target.textOffset, gotoTargets().single().textOffset)
    }

    fun testNavigationRefreshesWhenOnlyTheDeclarationFileChanges() {
        val first = myFixture.addFileToProject("node_modules/widgets/first.d.ts", "export declare const ActualWidget: unknown;")
        val second = myFixture.addFileToProject("node_modules/widgets/second.d.ts", "// moved\nexport declare const ActualWidget: unknown;")
        val caller = navigationCaller()
        publishNavigation(caller, first)
        assertEquals(first.virtualFile, gotoTargets().single().containingFile.virtualFile)
        publishNavigation(caller, second)
        assertEquals(second.virtualFile, gotoTargets().single().containingFile.virtualFile)
        assertEquals(second.text.indexOf("ActualWidget"), gotoTargets().single().textOffset)
    }

    fun testMissingDeclarationsFallBackToJsModuleThenConfiguration() {
        val declaration = myFixture.addFileToProject("node_modules/widgets/index.d.ts", "export declare const ActualWidget: unknown;")
        val javascript = myFixture.addFileToProject("node_modules/widgets/index.js", "exports.ActualWidget = { render() {} };")
        val caller = navigationCaller()
        val configuration = publishNavigation(caller, declaration, javascript)
        WriteCommandAction.runWriteCommandAction(project) { declaration.delete() }
        assertEquals(javascript.virtualFile, gotoTargets().single().containingFile.virtualFile)
        WriteCommandAction.runWriteCommandAction(project) { javascript.delete() }
        assertEquals(configuration.virtualFile, gotoTargets().single().containingFile.virtualFile)
    }

    fun testStaleCoordinatesFallBackToTheFileInsteadOfAnotherToken() {
        val declaration = myFixture.addFileToProject("node_modules/widgets/index.d.ts", "export declare const ActualWidget: unknown;")
        val caller = navigationCaller()
        publishNavigation(caller, declaration, columnOverride = 1)
        val target = gotoTargets().single()
        assertEquals(declaration.virtualFile, target.containingFile.virtualFile)
        assertEquals(0, target.textOffset)
    }

    fun testNativeComponentNavigationStillTargetsItsKotlinClass() {
        val source = component()
        myFixture.configureByText("Usage.kt", """
            package usage
            import sample.Counter
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() { Coun<caret>ter(step = 2) }
        """.trimIndent())
        refresh()
        val target = gotoTargets().single()
        assertEquals(source.virtualFile, target.containingFile.virtualFile)
        val component = source.declarations.filterIsInstance<KtClass>().single()
        assertEquals(component.textOffset, target.textOffset)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("step =") + 1)
        assertEquals(component.declarations.filterIsInstance<KtProperty>().single { it.name == "step" }.textOffset,
            gotoTargets().single().textOffset)
    }

    fun testOrdinaryKotlinNavigationIsNotRedirected() {
        val file = myFixture.configureByText("Ordinary.kt", "fun ordinary() = 1\nfun caller() = ord<caret>inary()")
        val target = gotoTargets().single()
        assertEquals(file.virtualFile, target.containingFile.virtualFile)
        assertTrue(target is KtNamedFunction)
        assertEquals("ordinary", (target as KtNamedFunction).name)
    }

    fun testSlotNavigationDoesNotSelectAnUnrelatedPropWithTheSameName() {
        val source = myFixture.addFileToProject("sample/Panel.kt", """
            package sample
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            @VueComponent @SlotNames("header")
            class Panel : Component() { @Prop private val header by property("") }
        """.trimIndent()) as KtFile
        myFixture.configureByText("SlotNavigation.kt", """
            import sample.Panel
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() { Panel { slots.he<caret>ader {} } }
        """.trimIndent())
        refresh()
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        val target = gotoTargets().single()
        assertEquals(source.declarations.filterIsInstance<KtClass>().single().textOffset, target.textOffset)
    }

    private fun navigationCaller(): KtFile = myFixture.configureByText("Usage.kt", """
        package usage
        import widgets.Widget
        import com.IceCreamQAQ.KVUE.vdom.RenderGroup
        fun RenderGroup.page() { Wid<caret>get(title = "hello") }
    """.trimIndent()) as KtFile

    fun testScopedSlotFieldNavigationReturnsToItsSchema() {
        val source = myFixture.addFileToProject("sample/Rows.kt", """
            package sample
            import com.IceCreamQAQ.KVUE.Component
            import com.IceCreamQAQ.KVUE.annotation.*
            @VueComponent class Rows : Component() {
                @Slot("item") interface Item { val label: String }
            }
        """.trimIndent()) as KtFile
        myFixture.configureByText("ScopedNavigation.kt", """
            import sample.Rows
            import com.IceCreamQAQ.KVUE.vdom.RenderGroup
            fun RenderGroup.page() { Rows { slots.item { println(this.la<caret>bel) } } }
        """.trimIndent())
        refresh()
        assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        val target = gotoTargets().single()
        val property = PsiTreeUtil.findChildrenOfType(source, KtProperty::class.java).single()
        assertEquals(property.textOffset, target.textOffset)
        assertEquals(source.virtualFile, target.containingFile.virtualFile)
    }

    private fun publishNavigation(caller: KtFile, source: PsiFile, javascript: PsiFile? = null, columnOverride: Int? = null): PsiFile {
        val configuration = myFixture.tempDirFixture.getFile("kvue.components.json")?.let {
            com.intellij.psi.PsiManager.getInstance(project).findFile(it)
        } ?: myFixture.addFileToProject("kvue.components.json", "{}")
        val report = JsonParser.parseString("""
            {"schemaVersion":2,"components":[{"package":"widgets","name":"Widget","module":"widgets","exportName":"ActualWidget",
              "props":[{"name":"title","memberName":"title","kotlin":"String","required":true,"variadic":false}],
              "events":[]}],"schemas":[{"package":"widgets","name":"Widget","text":"package widgets\ninterface Widget"}]}
        """.trimIndent()).asJsonObject
        val component = report.getAsJsonArray("components")[0].asJsonObject
        component.addProperty("source", source.virtualFile.path)
        javascript?.let { component.addProperty("moduleSource", it.virtualFile.path) }
        val offset = source.text.indexOf("ActualWidget")
        component.add("navigation", JsonObject().apply {
            addProperty("file", source.virtualFile.path)
            addProperty("line", source.text.take(offset).count { it == '\n' } + 1)
            addProperty("column", columnOverride ?: (offset - source.text.lastIndexOf('\n', offset - 1)))
            addProperty("length", "ActualWidget".length)
            addProperty("text", "ActualWidget")
        })
        val root = Path.of(caller.virtualFile.parent.path)
        val external = ExternalSnapshot(listOf(ExternalLibrary(Path.of(configuration.virtualFile.path), listOf(root), ExternalComponents.parse(report))))
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt { ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan(external) } }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
        return configuration
    }

    private fun gotoTargets(): Array<PsiElement> = allowAnalysisOnEdt {
        ReadAction.compute<Array<PsiElement>, RuntimeException> {
            GotoDeclarationAction.findAllTargetElements(project, myFixture.editor, myFixture.caretOffset)
        }
    }

    fun testKotlinJsModuleResolvesVirtualDeclarations() {
        val manager = FacetManager.getInstance(module)
        val facet = WriteAction.compute<org.jetbrains.kotlin.idea.facet.KotlinFacet, RuntimeException> {
            val type = KotlinFacetType.INSTANCE
            val configuration = type.createDefaultConfiguration()
            configuration.settings.useProjectSettings = false
            configuration.settings.compilerArguments = K2JSCompilerArguments()
            configuration.settings.targetPlatform = JsPlatforms.defaultJsPlatform
            val created = manager.createFacet(type, "Kotlin", configuration, null)
            manager.createModifiableModel().apply { addFacet(created); commit() }
            created
        }
        try {
            val stdlib = File(System.getProperty("kvue.test.js.stdlib"))
            PsiTestUtil.addLibrary(module, "kotlin-stdlib-js", stdlib.parent, stdlib.name)
            component()
            val caller = myFixture.configureByText("JsUsage.kt", """
                package usage
                import sample.Counter
                import com.IceCreamQAQ.KVUE.vdom.RenderGroup
                fun RenderGroup.page() { Counter(step = 2) }
            """.trimIndent()) as KtFile
            val owner = ReadAction.compute<org.jetbrains.kotlin.analysis.api.projectStructure.KaModule, RuntimeException> { KaModuleProvider.getModule(project, caller, null) }
            assertEquals(JsPlatforms.defaultJsPlatform, owner.targetPlatform)
            refresh()
            assertEquals("step", resolveCall(caller).valueParameters.first().name)
            assertEmpty(myFixture.doHighlighting(HighlightSeverity.ERROR))
        } finally {
            WriteAction.run<RuntimeException> { manager.createModifiableModel().apply { removeFacet(facet); commit() } }
        }
    }

    private fun component(): KtFile = myFixture.addFileToProject("sample/Counter.kt", """
        package sample
        import com.IceCreamQAQ.KVUE.Component
        import com.IceCreamQAQ.KVUE.annotation.*
        @VueComponent class Counter : Component() {
            @Prop private val step by property(1)
            @Emit private val changed: (Int, String) -> Unit by event()
        }
    """.trimIndent()) as KtFile

    private fun refresh() {
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        val service = project.service<KvueProjectService>()
        val scan = allowAnalysisOnEdt { ReadAction.compute<KvueProjectService.Scan, RuntimeException> { service.scan() } }
        assertEmpty(scan.diagnostics)
        WriteAction.run<RuntimeException> { service.publish(scan) }
    }

    private fun resolveCall(file: KtFile, name: String = "Counter"): KtNamedFunction = allowAnalysisOnEdt {
        ReadAction.compute<KtNamedFunction, RuntimeException> {
            val call = PsiTreeUtil.findChildrenOfType(file, KtCallExpression::class.java).single { it.calleeExpression?.text == name }
            val target = call.calleeExpression!!.mainReference?.resolve()
            assertTrue("Expected a virtual extension, got $target", target is KtNamedFunction)
            analyze(file) {
                assertEquals((target as KtNamedFunction).valueParameters.map { it.name }, target.symbol.valueParameters.map { it.name.asString() })
            }
            target as KtNamedFunction
        }
    }
}
