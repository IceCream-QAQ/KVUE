package com.IceCreamQAQ.KVUE.codegen

import com.IceCreamQAQ.KVUE.codegen.ide.*
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.STRING
import kotlin.test.*

class IdeDiagnosticsTest {
    private fun diagnose(facts: DiagnosticData, anchors: Int = 1): List<IdeDiagnostic> {
        val response = IdeDiagnosticBridge.diagnose(facts)
        val decoded = IdeDiagnosticBridge.decode(response, anchors)
        assertEquals(IdeDiagnosticBridge.evaluate(facts), decoded)
        return decoded
    }

    @Test fun propNeedsAnOptionalZeroArgumentComponentDelegate() {
        fun prop(required: Boolean = false, owner: String = "com.IceCreamQAQ.KVUE.Component", args: Int = 0, params: Int = 0) =
            diagnose(EditorFacts.prop("label", required, "$owner.property", args, params))
        assertEquals("OPTIONAL_PROP_DEFAULT", prop().single().code)
        assertTrue(prop(required = true).isEmpty())
        assertTrue(prop(owner = "other.Component").isEmpty())
        assertTrue(prop(args = 1).isEmpty())
        assertTrue(prop(params = 1).isEmpty())
    }

    @Test fun slotPlacementPrecedesCaptureAndIncompleteCallsStayQuiet() {
        val content = "com.IceCreamQAQ.KVUE.vdom.ComponentContent"
        fun slot(owner: Boolean = false, resolved: Boolean? = true, parameter: String? = content,
                 result: String? = null, direct: Boolean = true, capture: Boolean = false) =
            diagnose(EditorFacts.slot(owner, resolved, parameter, result, direct, capture)).singleOrNull()?.code
        assertNull(slot(owner = true, direct = false))
        assertNull(slot(resolved = false, direct = false))
        assertNull(slot(parameter = null, result = content))
        assertEquals("SLOT_PLACEMENT", slot(resolved = null, parameter = null))
        assertEquals("SLOT_PLACEMENT", slot(direct = false, capture = true))
        assertEquals("SLOT_CAPTURE", slot(capture = true))
    }

    @Test fun everyBranchMustMatchTheDomain() {
        fun value(type: String?, constant: String? = null) = EditorFacts.value(type, constant)
        fun check(vararg values: DiagnosticData) = diagnose(EditorFacts.call(listOf("size"), emptyList(),
            listOf(EditorFacts.argument(1, "size", listOf("=small", "number"), values.toList(), null))), 2)
        assertTrue(check(value(null), value("kotlin.Nothing"), value("com.IceCreamQAQ.KVUE.OptionalProp.Omitted"),
            value("kotlin.String", "small"), value("kotlin.Double")).isEmpty())
        val result = check(value("kotlin.String", "small"), value("kotlin.String", "unknown"), value("kotlin.Boolean"))
        assertEquals(IdeDiagnostic("JS_DOMAIN", "KVUE: 'size' requires one of small, number.", 1), result.single())
        assertEquals("JS_DOMAIN", check(value("kotlin.String")).single().code)
        assertEquals("JS_DOMAIN", check(EditorFacts.value(null, null, resolved = true)).single().code)
    }

    private fun binding(index: Int = 1, variable: String? = "state", isVal: Boolean = false, visible: Boolean = true,
                        reference: Boolean = true, variadic: Boolean = false, dom: Boolean = false, accepts: Boolean? = true) =
        EditorFacts.argument(index, "vModel", emptyList(), emptyList(),
            EditorFacts.binding("modelValue", "update", variadic, dom, reference, variable, isVal, visible, accepts, false))

    @Test fun requiredBindingsConflictsAndArgumentLocations() {
        fun call(vararg arguments: DiagnosticData, supplied: List<String> = emptyList()) =
            diagnose(EditorFacts.call(supplied, listOf("modelValue"), arguments.toList()), arguments.size + 1)
        assertEquals("REQUIRED_PROP", call().single().code)
        assertEquals(0, call().single().anchor)
        assertTrue(call(supplied = listOf("modelValue")).isEmpty())
        assertTrue(call(binding()).isEmpty())
        val issues = call(binding(), binding(2), supplied = listOf("update"))
        assertEquals(listOf(1, 1, 2, 2), issues.map { it.anchor })
        assertEquals(listOf("BINDING_ALIAS", "BINDING_CONFLICT").let { it + it }, issues.map { it.code })
    }

    @Test fun bindingUsesKotlinTypeRelationsAndSkipsUnknowns() {
        fun issue(argument: DiagnosticData) = diagnose(EditorFacts.call(emptyList(), emptyList(), listOf(argument)), 2)
            .singleOrNull()?.code
        assertEquals("BINDING_TARGET", issue(binding(reference = false)))
        assertEquals("BINDING_READ_ONLY", issue(binding(isVal = true, visible = false)))
        assertEquals("BINDING_SETTER", issue(binding(visible = false, accepts = false)))
        assertEquals("BINDING_EVENT", issue(binding(accepts = false)))
        assertEquals("BINDING_EVENT", issue(binding(variadic = true)))
        assertNull(issue(binding(accepts = false, dom = true)))
        assertNull(issue(binding(accepts = null)))
        assertNull(issue(binding(variable = null, accepts = false)))
    }

    @Test fun componentsAndSlotsAreValidatedWithoutAnIde() {
        fun facts() = ComponentFacts(true, true, "PUBLIC", false, false, false, false,
            listOf("com.IceCreamQAQ.KVUE.Component"), listOf("INTERNAL"))
        val model = ComponentModel(ClassName("demo", "Field"), emptyList(), emptyList())
        assertTrue(diagnose(facts().request(model)).isEmpty())
        val invalid = model.copy(props = listOf(PropModel("key", "key", STRING, false, true)))
        assertEquals("DSL_PARAMETER", diagnose(facts().request(invalid)).single().code)
        val duplicate = facts().apply {
            slot(0, "header", true, "PUBLIC", emptyList())
            slot(0, "header", true, "PUBLIC", emptyList())
        }
        assertEquals("SLOT_NAMES", diagnose(duplicate.request(model)).single().code)
        val inherited = facts().apply {
            slot(0, "header", true, "PUBLIC", emptyList())
            slot(1, "header", true, "PUBLIC", emptyList())
        }
        assertTrue(diagnose(inherited.request(model)).isEmpty())
    }
}
