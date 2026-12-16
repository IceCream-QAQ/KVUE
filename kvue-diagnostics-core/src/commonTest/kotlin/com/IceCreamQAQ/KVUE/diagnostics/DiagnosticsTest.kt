package com.IceCreamQAQ.KVUE.diagnostics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** These tests run without KotlinPoet, KSP, the compiler or an IDE on the test classpath. */
class DiagnosticsTest {
    private val component = ComponentDiagnostics(null, emptyList())

    @Test fun declarationNamesKeepTheOriginalMemberForReporting() {
        val signature = ComponentSignature(
            propNames = listOf("title", "key", "onUpdate", "bindTitle"),
            events = listOf(EventSignature("changed", "update", "onUpdate"), EventSignature("malformed", ":", "on")),
            bindingNames = listOf("bindTitle"),
            exposed = listOf(ExposedName("first", "item"), ExposedName("second", "item"), ExposedName("rawInstance", "raw")),
            slotNames = listOf("header"), hasInstance = true,
        )
        val issues = mutableListOf<Pair<String, String?>>()
        component.model(signature) { issue, member -> issues.add(issue.code to member) }
        assertEquals(listOf("DSL_PARAMETER" to "key", "DSL_PARAMETER" to "changed", "EVENT_NAME" to "malformed",
            "BINDING_NAMES" to null, "EXPOSE_NAMES" to "second", "EXPOSE_NAMES" to "rawInstance"), issues)
    }

    @Test fun classAndSlotNamesAreScopedToTheirOwner() {
        assertTrue(component.collisions("sample.Panel", listOf("other.PanelVue"), false).isEmpty())
        assertEquals(listOf("GENERATED_CLASS", "GENERATED_FUNCTION"),
            component.collisions("sample.Panel", listOf("sample.PanelNode"), true).map { it.code })
        assertNull(component.slot(0, "row", true, "PUBLIC", emptyList()))
        assertNull(component.slot(1, "row", true, "PUBLIC", emptyList()))
        assertEquals("SLOT_NAMES", component.slot(1, "row", true, "PUBLIC", emptyList())?.code)
        assertEquals("SLOT_FIELD_NAMES", component.slotFields(listOf("id", "id"))?.code)
    }

    @Test fun domainDistinguishesUnknownTypesFromGenericParameters() {
        val values = listOf(DomainValue(null), DomainValue("kotlin.Int"), DomainValue("kotlin.String", "auto"))
        val width = CallArgument(1, "width", listOf("number", "=auto"), values, null)
        fun check(arg: CallArgument) = CallDiagnostics.call(listOf("width"), emptyList(), listOf(arg))
        assertTrue(check(width).isEmpty())
        val issue = check(width.copy(values = values + DomainValue(null, resolved = true))).single()
        assertEquals("JS_DOMAIN", issue.code)
        assertEquals(1, issue.anchor)
        assertEquals("KVUE: 'width' requires one of number, auto.", issue.rendered)
    }

    @Test fun bindingFactsAndSourceLocationsNeedNoCompilerObjects() {
        val binding = BindingFacts("value", "update", variadic = false, nativeDom = false, reference = true,
            variable = "text", isVal = false, setterVisible = true, acceptsEvent = false, acceptsNullableAny = false)
        fun check(facts: BindingFacts) = CallDiagnostics.call(listOf("bindValue"), listOf("value"),
            listOf(CallArgument(2, "bindValue", emptyList(), emptyList(), facts)))
        assertEquals("BINDING_EVENT", check(binding).single().code)
        assertEquals(2, check(binding).single().anchor)
        assertTrue(check(binding.copy(nativeDom = true)).isEmpty())
        assertEquals("BINDING_READ_ONLY", check(binding.copy(isVal = true)).single().code)
        assertEquals("BINDING_SIGNATURE", check(binding.copy(hasEventValue = false)).single().code)
    }

    @Test fun booleanWriteBackDoesNotBypassOtherBindingChecks() {
        val model = BindingFacts("modelValue", "onUpdateModelValue", false, false, true, "enabled",
            false, true, false, false, booleanTarget = true)
        fun check(binding: BindingFacts, domain: List<String> = emptyList()) =
            CallDiagnostics.call(listOf("vModel"), emptyList(), listOf(CallArgument(
                1, "vModel", domain, listOf(DomainValue("kotlin.Boolean")), binding
            ))).map { it.code }
        assertTrue(check(model, listOf("boolean", "string")).isEmpty())
        assertEquals(listOf("JS_DOMAIN"), check(model, listOf("number", "string")))
        assertEquals(listOf("BINDING_EVENT"), check(model.copy(prop = "visible")))
        assertEquals(listOf("BINDING_SETTER"), check(model.copy(setterVisible = false)))
        assertEquals(listOf("BINDING_READ_ONLY"), check(model.copy(isVal = true)))
    }
}
