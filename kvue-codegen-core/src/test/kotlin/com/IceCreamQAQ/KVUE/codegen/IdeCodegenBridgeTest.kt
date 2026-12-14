package com.IceCreamQAQ.KVUE.codegen

import com.IceCreamQAQ.KVUE.codegen.ide.IdeCodegenBridge
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IdeCodegenBridgeTest {
    @Test fun preservesAllEditorInputShapes() {
        val t = TypeVariableName("T")
        val nested = ClassName("demo", "Outer", "Row")
        val type = MAP.parameterizedBy(STRING, LIST.parameterizedBy(WildcardTypeName.producerOf(nested.copy(nullable=true))))
        val callback = LambdaTypeName.get(receiver = STRING, parameters = listOf(ParameterSpec.unnamed(t)), returnType = type)
            .copy(nullable = true, suspending = true)
        val props = listOf(
            PropModel("modelValue", "modelValue", STRING, false, true, domain = listOf("=a", "=b")),
            PropModel("item", "item", callback, true, false),
            PropModel("rest", "rest", Dynamic, false, false, true, true),
            PropModel("target", "target", LIST.parameterizedBy(WildcardTypeName.consumerOf(t)), false, false),
            PropModel("values", "values", LIST.parameterizedBy(STAR), false, false),
        )
        val model = ComponentModel(ClassName("demo","Panel"), props,
            listOf(EventModel("change","update:modelValue",listOf(STRING))),
            JsImportModel("widgets", "Panel"), KModifier.INTERNAL,
            methods = listOf(ExposedMethodModel("reset","reset",listOf(ExposedParameterModel("value",STRING,true)),UNIT)),
            exposedProperties = listOf(ExposedPropertyModel("selected","selection",type,true)),
            slotNames = listOf("header"),
            scopedSlots = listOf(SlotModel("footer",listOf(SlotPropertyModel("slotProps","row",t)))),
            typeParameters = listOf(t),
        )
        val request = IdeCodegenBridge.request(model)
        assertEquals(model, IdeCodegenBridge.decodeModel(request))
        val result = IdeCodegenBridge.generateDeclarations(request)
        assertEquals(IdeCodegenBridge.declarations(model), result)
        assertEquals("modelValue", (result["bindings"] as Map<*, *>)["vModel"])
        assertTrue(result["source"].toString().contains("IDE declaration only"))
    }
}
