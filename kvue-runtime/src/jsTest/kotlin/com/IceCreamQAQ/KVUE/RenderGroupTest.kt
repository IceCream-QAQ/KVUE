package com.IceCreamQAQ.KVUE

import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.vdom.ComponentContent
import com.IceCreamQAQ.KVUE.vdom.ComponentContentScope
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.bindComponentContent
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
import com.IceCreamQAQ.KVUE.vdom.knode.StringKNode
import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.createTextVNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RenderGroupTest {
    @Test
    fun promotingASingleChildKeepsOrderAndPreviousResults() {
        val group = RenderGroup()
        assertTrue(group.buildChildren().isEmpty())

        val first = ElementNode("custom-tag")
        group.addElement(first)
        assertSame(first, group.singleChild)
        first.property("title", "before")
        val previous = group.buildChildren()
        assertEquals(1, previous.size)

        val raw = createTextVNode("middle")
        group.addVNode(raw)
        assertNull(group.singleChild)
        group.addElement(StringKNode("last"))
        first.property("title", "after")
        val children = group.buildChildren()
        assertEquals(3, children.size)
        assertEquals("custom-tag", children[0].asDynamic().type as String)
        assertEquals("after", children[0].asDynamic().props.title as String)
        assertSame(raw, children[1])
        assertEquals("last", children[2].asDynamic().children as String)
        assertEquals("before", previous.single().asDynamic().props.title as String)
    }

    @Test
    fun wrappedComponentDefaultSlotRebuildsEmptySingleAndMultipleChildren() {
        val vue = jso("name" to "SlotHost")
        val node = ElementNode(JsComponentDefinition(vue, "SlotHost"))
        var count = 0
        var calls = 0
        bindComponentContent(node, ComponentContent {
            calls++
            repeat(count) { addElement(StringKNode("item-$it")) }
        }, ::ComponentContentScope)
        val vnode = node.buildVNode().asDynamic()
        assertTrue(vnode.type === vue)
        assertEquals(0, calls)

        fun renderSlot(): List<String> {
            val children = vnode.children["default"]().unsafeCast<Array<VNode>>()
            return children.map { it.asDynamic().children as String }
        }

        assertTrue(renderSlot().isEmpty())
        count = 1
        assertEquals(listOf("item-0"), renderSlot())
        count = 3
        assertEquals(listOf("item-0", "item-1", "item-2"), renderSlot())
        count = 0
        assertTrue(renderSlot().isEmpty())
        assertEquals(4, calls)
    }
}
