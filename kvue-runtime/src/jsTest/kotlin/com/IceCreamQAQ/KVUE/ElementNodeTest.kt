package com.IceCreamQAQ.KVUE

import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.vdom.SlotScope
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
import com.IceCreamQAQ.KVUE.vdom.knode.StringKNode
import com.IceCreamQAQ.KVUE.vdom.knode.css
import com.IceCreamQAQ.KVUE.vdom.knode.style
import com.IceCreamQAQ.KVUE.vue.Fragment
import com.IceCreamQAQ.KVUE.vue.Teleport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ElementNodeTest {
    private class CustomScope(props: Any?) : SlotScope(props) {
        val label = "second"
    }

    @Test
    fun builtNativeVNodesKeepIndependentPropsAfterChainedChanges() {
        val node = ElementNode("button")
        val firstHandler = { _: Any? -> Unit }
        val secondHandler = { _: Any? -> Unit }
        node.property("class", "base")
        node.property("title", "before")
        node.property("onClick", firstHandler)
        val first = node.buildVNode().asDynamic().props
        val repeated = node.buildVNode().asDynamic().props
        assertFalse(first === repeated)

        node.css { +"active" }.style { this["color"] = "red" }
        node.listener("onClick", firstHandler)
        node.listener("onClick", secondHandler)
        node.property("title", "after")
        val last = node.buildVNode().asDynamic().props
        assertEquals("base", first["class"] as String)
        assertEquals("undefined", jsTypeOf(first.style))
        assertEquals("before", first.title as String)
        assertTrue(first.onClick === firstHandler)
        assertEquals("base active", last["class"] as String)
        assertEquals("red", last.style.color as String)
        assertEquals("after", last.title as String)
        assertEquals(2, last.onClick.length as Int)
        assertTrue(last.onClick[0] === firstHandler && last.onClick[1] === secondHandler)
    }

    @Test
    fun vueClassAndStyleNormalizationDoesNotReplaceTheOriginalInputs() {
        val node = ElementNode("div")
        val classes = arrayOf("before")
        val styles = arrayOf(jso("color" to "red"))
        node.property("class", classes)
        node.property("style", styles)
        val first = node.buildVNode().asDynamic().props
        classes[0] = "after"
        styles[0] = jso("color" to "blue")
        val last = node.buildVNode().asDynamic().props
        assertEquals("before", first["class"] as String)
        assertEquals("red", first.style.color as String)
        assertEquals("after", last["class"] as String)
        assertEquals("blue", last.style.color as String)
    }

    @Test
    fun nativePropsTreatPrototypeNamesAsOrdinaryOwnKeys() {
        val node = ElementNode("custom-tag")
        val handler = { _: Any? -> Unit }
        val value = jso("inherited" to true)
        node.property("hasOwnProperty", false)
        node.property("__proto__", value)
        node.listener("constructor", handler)
        val first = node.buildVNode().asDynamic().props
        node.property("title", "copy")
        val second = node.buildVNode().asDynamic().props
        for (props in arrayOf(first, second)) {
            assertTrue(js("Object.getPrototypeOf")(props) === js("Object.prototype"))
            assertTrue(props["__proto__"] === value)
            assertEquals("undefined", jsTypeOf(props.inherited))
            assertTrue(props.constructor === handler)
            assertFalse(props.hasOwnProperty as Boolean)
        }
    }

    @Test
    fun nativeCallbackCompositionSurvivesReplacement() {
        val calls = mutableListOf<String>()
        val node = ElementNode("custom-tag")
        val first = { calls.add("first") }
        val second = { calls.add("second") }
        node.property("onChange", first)
        node.appendCallback("onChange", second)
        node.appendCallback("onChange", second)
        val original = node.buildVNode().asDynamic().props
        node.property("onChange", second)
        node.appendCallback("onChange", first)
        original.onChange()
        node.buildVNode().asDynamic().props.onChange()
        assertEquals(listOf("first", "second", "second", "first"), calls)
    }

    @Test
    fun appendingDefaultBlocksPreservesOrderScopesAndLazyRendering() {
        val node = ElementNode("div")
        var calls = 0
        node.slot("default") {
            assertNull(slotProps)
            addElement(StringKNode("first ${++calls}"))
        }
        assertEquals(0, calls)
        val first = node.buildVNode().asDynamic()
        assertEquals("first 1", first.children as String)
        assertNotNull(first.props)

        node.slot("default", ::CustomScope) { addElement(StringKNode(label)) }
        node.slot("default") { addElement(StringKNode("third")) }
        assertEquals(1, calls)
        val children = node.buildVNode().asDynamic().children
        assertEquals(3, children.length as Int)
        assertEquals("first 2", children[0].children as String)
        assertEquals("second", children[1].children as String)
        assertEquals("third", children[2].children as String)
    }

    @Test
    fun namedSlotsOnNativeTagsStillFailAfterADefaultBlock() {
        val node = ElementNode("span")
        node.slot("default") { addElement(StringKNode("body")) }
        node.slot("header") { addElement(StringKNode("header")) }
        assertFailsWith<IllegalStateException> { node.buildVNode() }
    }

    @Test
    fun textShortcutIsLimitedToNativeElementsWithOneNonEmptyTextNode() {
        fun withText(node: ElementNode, text: String): dynamic {
            node.slot("default") { addElement(StringKNode(text)) }
            return node.buildVNode().asDynamic().children
        }

        assertNull(ElementNode("div").buildVNode().asDynamic().children)
        assertTrue(withText(ElementNode("span"), "") is Array<*>)
        for (type in listOf(Fragment, Teleport)) {
            val empty = ElementNode(type).buildVNode().asDynamic().children as Array<*>
            assertTrue(empty.isEmpty())
            val children = withText(ElementNode(type), "group") as Array<*>
            assertEquals("group", children[0].asDynamic().children as String)
        }
    }
}
