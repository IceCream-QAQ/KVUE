package com.IceCreamQAQ.KVUE.importer

import com.IceCreamQAQ.KVUE.importer.fixtures.controls.*
import com.IceCreamQAQ.KVUE.importer.fixtures.elementplus.ElSwitch
import com.IceCreamQAQ.KVUE.kvui.text
import com.IceCreamQAQ.KVUE.provided
import com.IceCreamQAQ.KVUE.ref
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.createApp
import kotlinx.browser.document
import kotlin.test.*

private fun mount(node: VNode, test: (dynamic) -> Unit) {
    val host = document.createElement("div")
    val root: dynamic = js("({})")
    root.render = { node }
    val app = createApp(root)
    try {
        app.mount(host)
        test(host.asDynamic())
    } finally {
        app.unmount()
    }
}

class ContractTest {
    @Test fun openStringsReachTheNativeInputAndModel() {
        var password by ref("")
        val hint = "current-password"
        val group = RenderGroup()
        group.NativeEditor(type = "password", autocomplete = hint)
        val field = group.PasswordEditor(type = "password", autocomplete = hint, vModel = password)
        mount(field.buildVNode()) { host ->
            val input = host.querySelector("input")
            assertEquals("password", input.type as String)
            assertEquals(hint, input.autocomplete as String)
            input.value = "typed"
            input.dispatchEvent(js("new Event('input')"))
            assertEquals("typed", password)
        }
    }

    @Test fun switchConvertsUpdatesToBooleanOnlyForBooleanModels() {
        val group = RenderGroup()
        val state = ref(true)
        var enabled by state
        val model = group.ElSwitch(vModel = enabled).buildVNode().asDynamic().props
        assertEquals(true, model.modelValue)
        val update = model["onUpdate:modelValue"]
        for (value in arrayOf<Any?>(false, 0, -0.0, Double.NaN, "", null, js("undefined"))) {
            enabled = true
            update(value)
            assertEquals(false, state.value)
        }
        for (value in arrayOf<Any>(true, 1, -1, "0", "false", js("({})"), js("[]"))) {
            enabled = false
            update(value)
            assertEquals(true, state.value)
        }
        val alias = group.ElSwitch(bindModelValue = state.value).buildVNode().asDynamic().props
        alias["onUpdate:modelValue"](0)
        assertFalse(enabled)
        var original: Any? = null
        val manual = group.ElSwitch(modelValue = enabled, onUpdateModelValue = { original = it })
        manual.buildVNode().asDynamic().props["onUpdate:modelValue"]("false")
        assertEquals("false", original)
        assertFalse(enabled)
    }

    @Test fun intersectionRowsKeepTypeArgumentsAndDistinctJsKeys() {
        val first = MergedPickerRow(value = "a", label = "Alpha", ariaLabel2 = provided(""), ariaLabel = "camel")
        assertEquals("", first.ariaLabel2)
        assertEquals("camel", first.ariaLabel)
        assertEquals("", first.asDynamic()["aria-label"] as String)
        assertEquals("camel", first.asDynamic().ariaLabel as String)
        val cleared = MergedPickerRow(value = "b", label = "Beta", ariaLabel2 = provided(null))
        assertTrue(cleared.asDynamic()["aria-label"] === null)
        val second = MergedPickerRow(value = 42, label = "Count")
        assertEquals("undefined", jsTypeOf(second.asDynamic()["aria-label"]))
        val group = RenderGroup()
        mount(group.MergedPicker(entries = arrayOf(first)) {
            slots.item { text(entry.value.uppercase() + entry.ariaLabel) }
        }.buildVNode()) { assertEquals("Acamel", it.textContent as String) }
        mount(group.MergedPicker(entries = arrayOf(second)) {
            slots.item { text((entry.value + 1).toString()) }
        }.buildVNode()) { assertEquals("43", it.textContent as String) }
    }

    @Test fun recordsUsePlainKeysAndSurviveGenericSlotsAndUpdates() {
        val group = RenderGroup()
        val entry = PickerEntry("Alpha", "a")
        val keys = js("Object.keys")(entry).unsafeCast<Array<String>>()
        assertEquals(listOf("label", "value"), keys.toList())
        val selected = TextPickerEntry(label = "Bravo", value = "b", disabled = false)
        assertEquals(false, selected.disabled)
        var model = "before"
        var chained = ""
        val node = group.Picker(entries = arrayOf(entry), vModel = model) {
            slots.item {
                assertSame(entry, this.entry)
                val label: String = this.entry.label
                val choice: String = value
                text(label + choice)
            }
        }.onUpdateModelValue { chained = it }
        mount(node.buildVNode()) { host ->
            assertEquals("Alphaa", host.textContent as String)
            host.querySelector("button").click()
            assertEquals("a", model)
            assertEquals("a", chained)
        }
        mount(group.TextPicker(entries = arrayOf(selected), modelValue = "b") {
            slots.item { text(this.entry.label + this.entry.value) }
        }.buildVNode()) { assertEquals("Bravob", it.textContent as String) }
        val number = PickerEntry("Count", 2.0)
        var count = 0.0
        mount(group.Picker(entries = arrayOf(number), vModel = count).buildVNode()) {
            it.querySelector("button").click()
            assertEquals(2.0, count)
        }
    }

    @Test fun fixedAndOpenRowsKeepTheirIdentityAndFieldTypes() {
        val person = PeoplePerson(1.0, "Ada")
        val group = RenderGroup()
        mount(group.People(rows = arrayOf(person), rowKey = "name") {
            slots.cell { text(row.name) }
        }.buildVNode()) { assertEquals("Ada", it.textContent as String) }
        mount(group.Grid(rows = arrayOf(person), rowKey = "name") {
            slots.cell {
                assertSame(person, row)
                val field: Any? = value
                if (field is String) text(row.name + field)
            }
        }.buildVNode()) { assertEquals("AdaAda", it.textContent as String) }
    }

    @Test fun explicitArgumentsKeepNullableArrayAndEmptySelectionsSeparate() {
        val group = RenderGroup()
        var selected: String? = "first"
        val clear = PickerEntry<String?>("clear", null)
        mount(group.Picker(entries = arrayOf(clear), vModel = selected).buildVNode()) {
            it.querySelector("button").click()
            assertNull(selected)
        }
        val values = arrayOf("a", "b")
        var selection = emptyArray<String>()
        mount(group.Picker(entries = arrayOf(PickerEntry("both", values)), vModel = selection).buildVNode()) {
            it.querySelector("button").click()
            assertSame(values, selection)
        }
        val empty = group.Picker<String?>(entries = emptyArray(), modelValue = null)
        assertTrue(empty.buildVNode().asDynamic().props.modelValue === null)
    }

    @Test fun functionPropsAndEmitsAreInvokedOnceInOrder() {
        val group = RenderGroup()
        var order = ""
        val first: (org.w3c.dom.events.MouseEvent) -> Unit = { order += "A" }
        val prop = group.CallbackAction(onClick = first).onClick { it.preventDefault(); order += "B" }.onClick(first)
        prop.listener("onClick", first)
        val last: (org.w3c.dom.events.MouseEvent) -> Unit = { order += "D" }
        val emit = group.EmitAction(onClick = { order += "C" }).onClick(last).onClick(last)
        for (node in listOf(prop, emit)) mount(node.buildVNode()) { it.querySelector("button").click() }
        assertEquals("ABCD", order)
        val input = group.NativeEditor(onInput = { it.preventDefault() }, onSubmit = { it.preventDefault() })
        mount(input.buildVNode()) { host ->
            val event = js("new InputEvent('input', {cancelable: true})")
            host.querySelector("input").dispatchEvent(event)
            assertTrue(event.defaultPrevented as Boolean)
        }
        val solid = "solid"
        val variant = if (order.isNotEmpty()) solid else "quiet"
        val action = group.NativeAction(variant = provided(variant)).onClick { it.preventDefault() }
        assertEquals("solid", action.buildVNode().asDynamic().props.variant as String)
        val omitted = group.BareAction().buildVNode().asDynamic().props
        val explicit = group.BareAction(variant = provided(null)).buildVNode().asDynamic().props
        assertEquals("undefined", jsTypeOf(omitted.variant))
        assertTrue(explicit.variant === null)
    }
}
