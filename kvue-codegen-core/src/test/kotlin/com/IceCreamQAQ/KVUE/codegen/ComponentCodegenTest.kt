package com.IceCreamQAQ.KVUE.codegen

import com.IceCreamQAQ.KVUE.codegen.ide.IdeCodegenBridge
import com.squareup.kotlinpoet.ANY
import com.squareup.kotlinpoet.ARRAY
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComponentCodegenTest {
    @Test fun genericNativeComponentsShareOneDefinitionAndKeepTypeVariablesInBothApis() {
        val row = TypeVariableName("T", ANY)
        val picker = ComponentModel(
            ClassName("sample", "Picker"),
            props = listOf(PropModel("rows", "rows", ARRAY.parameterizedBy(row), false, true)),
            events = listOf(EventModel("selected", "selected", listOf(row))),
            scopedSlots = listOf(SlotModel("item", listOf(SlotPropertyModel("row", "row", row)))),
            methods = listOf(ExposedMethodModel("first", "first", emptyList(), row)),
            typeParameters = listOf(row),
        )
        val request = IdeCodegenBridge.request(picker)
        val publicType = IdeCodegenBridge.generateDeclarations(request + ("publicValue" to true))["publicType"] as String
        assertEquals(picker.vuePublicType(), publicType)
        assertTrue(publicType.contains("ReadonlyArray<T>"))
        assertTrue(publicType.contains("\"first\"(): T"))
        assertFalse(ComponentCodegen.generate(picker).single().toString().contains("KVUE_EXPORT_V1"))
        val exported = ComponentCodegen.generate(picker.copy(exportName = "PickerComponent")).single().toString()
        assertTrue(exported.contains("__kvue_export_PickerComponent"))
        assertTrue(exported.contains("KVUE_EXPORT_V1"))
        assertEquals(picker.typeParameters, IdeCodegenBridge.decodeModel(request).typeParameters)
        assertEquals(IdeCodegenBridge.declarations(picker), IdeCodegenBridge.generateDeclarations(request))
        // Earlier v1 clients sent names without an upper-bound list.
        assertEquals("T", IdeCodegenBridge.decodeModel(request - "bounds").typeParameters.single().name)
        for (editor in listOf(false, true)) {
            val file = ComponentCodegen.generate(picker, declarationsOnly = editor).single()
            val types = file.members.filterIsInstance<TypeSpec>().associateBy { it.name }
            val dsl = file.members.filterIsInstance<FunSpec>().single()
            assertEquals(listOf(row), dsl.typeVariables)
            assertEquals(ARRAY.parameterizedBy(row), dsl.parameters.first().type)
            assertEquals(picker.nodeName.parameterizedBy(row), dsl.returnType)
            val vue = types.getValue("PickerVue")
            assertTrue(vue.typeVariables.isEmpty())
            assertEquals(1, vue.propertySpecs.count { it.name == "definition" })
            assertEquals(!editor, vue.funSpecs.any { it.name == "createDefinition" })
            val ref = vue.funSpecs.single { it.name == "ref" }
            assertEquals(listOf(row), ref.typeVariables)
            assertTrue(ref.returnType.toString().contains("PickerInstance<T>"))
            val instance = types.getValue("PickerInstance")
            assertEquals(row, instance.funSpecs.single { it.name == "first" }.returnType)
            val scope = vue.typeSpecs.single { it.name == "SlotScopes" }.typeSpecs.single()
            assertEquals(row, scope.propertySpecs.single { it.name == "row" }.type)
        }
    }

    @Test fun slotsHaveDedicatedScopesAndPreserveTheNodeType() {
        val model = ComponentModel(ClassName("sample", "Panel"), emptyList(), emptyList(),
            slotNames = listOf("header", "footer", "empty-state", "emptyState"))
        val built = ComponentCodegen.generate(model).single()
        val editor = ComponentCodegen.generate(model, true).single()
        for (file in listOf(built, editor)) {
            val types = file.members.filterIsInstance<TypeSpec>().associateBy { it.name }
            val scopes = types.getValue("PanelVue").typeSpecs.associateBy { it.name }
            assertEquals(ClassName("com.IceCreamQAQ.KVUE.vdom", "ComponentContentScope"), scopes.getValue("Content").superclass)
            val slots = scopes.getValue("Slots").funSpecs.associateBy { it.name }
            val contentType = ClassName("com.IceCreamQAQ.KVUE.vdom", "SlotContent").parameterizedBy(ClassName("com.IceCreamQAQ.KVUE.vdom", "SlotScope"))
            assertEquals(contentType.copy(nullable = true), slots.getValue("header").parameters.single().type)
            assertEquals(contentType.copy(nullable = true), slots.getValue("footer").parameters.single().type)
            types.getValue("PanelNode").funSpecs.filter { it.name == "slot" }.forEach { assertEquals(model.nodeName, it.returnType) }
            val content = file.members.filterIsInstance<FunSpec>().single().parameters.single { it.name == "content" }
            assertEquals(ClassName("com.IceCreamQAQ.KVUE.vdom", "ComponentContent").parameterizedBy(model.contentName).copy(nullable = true), content.type)
        }
        assertEquals(4, model.slotMembers.values.toSet().size)
        assertEquals(setOf("PanelVue", "PanelNode", "PanelInstance"),
            model.generatedClassNames.map { it.simpleName }.toSet())
    }

    @Test fun scopedSlotPropertiesHaveMatchingEditorTypesAndAvoidReceiverCollisions() {
        val collisions = listOf(SlotPropertyModel("slotProps", "slotProps", INT), SlotPropertyModel("slotPropsProp", "slot-props-prop", STRING))
        assertEquals(slotPropertyNames(collisions), slotPropertyNames(collisions.reversed()))
        val model = ComponentModel(ClassName("sample", "Rows"), emptyList(), emptyList(), scopedSlots = listOf(
            SlotModel("default", listOf(SlotPropertyModel("row", "row", STRING), SlotPropertyModel("slotProps", "slotProps", INT))),
        ))
        for (editor in listOf(false, true)) {
            val generated = ComponentCodegen.generate(model, editor).single().toString()
            assertTrue(generated.contains("SlotContent<SlotScopes.default>?"), generated)
            assertTrue(generated.contains("val row: String"), generated)
            assertTrue(generated.contains("val slotPropsProp: Int"), generated)
        }
    }

    private val model = ComponentModel(
        ClassName("sample", "Counter"),
        listOf(PropModel("title", "title", STRING, false, true),
            PropModel("step", "step-size", INT, false, false),
            PropModel("note", "note", STRING.copy(nullable = true), true, false)),
        listOf(EventModel("changed", "update:modelValue", listOf(INT, STRING))),
        visibility = KModifier.INTERNAL,
    )

    @Test fun editorAndBuildHaveTheSameSignatures() {
        for (component in listOf(model, model.copy(jsImport = JsImportModel("widgets", "Counter")))) {
            val built = ComponentCodegen.generate(component).last().members.filterIsInstance<FunSpec>().single()
            val editor = ComponentCodegen.generate(component, declarationsOnly = true).single().members.filterIsInstance<FunSpec>().single()
            assertEquals(built.parameters, editor.parameters)
            assertEquals(built.receiverType, editor.receiverType)
            assertEquals(built.returnType, editor.returnType)
            assertEquals(built.modifiers, editor.modifiers)
            assertTrue(editor.parameters[2].type.toString().contains("OptionalProp<kotlin.String?>"))
            assertEquals("onUpdateModelValue", editor.parameters[3].name)
            assertEquals("com.IceCreamQAQ.KVUE.OptionalProp.Omitted", editor.parameters[2].defaultValue.toString())
        }
    }

    @Test fun virtualFilesContainNoJsImportsOrRuntimeImplementations() {
        val text = ComponentCodegen.generate(model.copy(jsImport = JsImportModel("widgets", "default")), true).single().toString()
        assertTrue(text.contains("object CounterVue"))
        assertTrue(text.contains("fun RenderGroup.Counter"))
        assertFalse(text.contains("@JsModule"))
        assertFalse(text.contains("rawCounter"))
        assertFalse(text.contains("this.addElement"))
    }

    @Test fun controlledPropsExposeBothNamedBindingsAndDefaultModelAlias() {
        val controlled = ComponentModel(ClassName("sample", "Editor"),
            listOf(PropModel("modelValue", "modelValue", STRING, false, true),
                PropModel("title", "title", STRING.copy(nullable = true), true, false)),
            listOf(EventModel("changed", "update:modelValue", listOf(STRING)),
                EventModel("titleChanged", "update:title", listOf(STRING.copy(nullable = true)))))
        val built = ComponentCodegen.generate(controlled).single().members.filterIsInstance<FunSpec>().single()
        val editor = ComponentCodegen.generate(controlled, true).single().members.filterIsInstance<FunSpec>().single()
        assertEquals(built.parameters, editor.parameters)
        assertEquals(listOf("bindModelValue", "vModel", "bindTitle"),
            built.parameters.filter { it.annotations.any { annotation -> annotation.typeName == ClassName("com.IceCreamQAQ.KVUE.annotation", "VBind") } }.map { it.name })
        assertTrue(built.parameters.first().defaultValue.toString().contains("requiredBindingProp"))
        assertTrue(built.parameters.find { it.name == "vModel" }!!.defaultValue.toString().contains("omittedBinding"))
        val conflicting = controlled.copy(props = controlled.props + PropModel("bindTitle", "other", STRING, false, false))
        assertEquals(listOf("bindTitle"), conflicting.bindingNameConflicts())
    }
}
