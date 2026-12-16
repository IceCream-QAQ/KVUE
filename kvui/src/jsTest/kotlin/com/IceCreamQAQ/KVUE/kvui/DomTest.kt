package com.IceCreamQAQ.KVUE.kvui

import com.IceCreamQAQ.KVUE.kvui.fixtures.DomChoiceHostVue
import com.IceCreamQAQ.KVUE.kvui.fixtures.DomChildrenHostVue
import com.IceCreamQAQ.KVUE.kvui.fixtures.DomModifiersHostVue
import com.IceCreamQAQ.KVUE.kvui.fixtures.DomStructureHostVue
import com.IceCreamQAQ.KVUE.kvui.fixtures.DomTextHostVue
import com.IceCreamQAQ.KVUE.kvui.fixtures.DomTextLeafHostVue
import com.IceCreamQAQ.KVUE.VueComponentType
import com.IceCreamQAQ.KVUE.provided
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.buildVNodes
import kotlin.js.Promise
import kotlin.test.*
import com.IceCreamQAQ.KVUE.vue.createApp
import com.IceCreamQAQ.KVUE.vue.nextTick

private external val document: dynamic

class DomTest {
    @Test
    fun directTextIsAnArgumentAndKeepsTheReturnedElementMutable() {
        var message = "first"
        val nodes = RenderFun {
            p(message, id = "intro", attributes = mapOf("id" to "fallback")).property("title", "kept")
            span(content = message, className = "caption", key = 0)
            div(id = "empty")
            div("")
            td("cell", colSpan = 2)
            p { text(message) }
            message = "later"
        }.buildVNodes()
        val intro = nodes[0].asDynamic()
        assertEquals("first", intro.children as String)
        assertEquals("intro", intro.props.id as String)
        assertEquals("kept", intro.props.title as String)
        val caption = nodes[1].asDynamic()
        assertEquals("first", caption.children as String)
        assertEquals("caption", caption.props["class"] as String)
        assertEquals(0, caption.key as Int)
        assertNull(caption.props.id)
        assertNull(nodes[2].asDynamic().children)
        assertEquals("", nodes[3].asDynamic().children[0].children as String)
        assertEquals(2, nodes[4].asDynamic().props.colspan as Int)
        assertEquals("later", nodes[5].asDynamic().children as String)
    }

    @Test
    fun appendedContentFollowsTheOriginalText() {
        val nodes = RenderFun {
            div("first").slot("default") { text("second") }
        }.buildVNodes()
        val children = nodes.single().asDynamic().children
        assertEquals("first", children[0].children as String)
        assertEquals("second", children[1].children as String)
    }

    @Test
    fun textLeafPropertiesKeepWireNamesFalsyValuesKeysAndMapPrecedence() {
        val nodes = RenderFun {
            label(className = "", hidden = false, tabIndex = 0, htmlFor = "field", key = 0) { text("name") }
            td(colSpan = 2, rowSpan = 3) { text("data") }
            span(title = "explicit", attributes = mapOf("title" to "other", "data-id" to "42")) { text("map") }
        }.buildVNodes()
        val label = nodes[0].asDynamic()
        assertEquals("field", label.props["for"] as String)
        assertEquals("", label.props["class"] as String)
        assertFalse(label.props.hidden as Boolean)
        assertEquals(0, label.props.tabindex as Int)
        assertEquals(0, label.key as Int)
        assertEquals(2, nodes[1].asDynamic().props.colspan as Int)
        assertEquals(3, nodes[1].asDynamic().props.rowspan as Int)
        assertEquals("explicit", nodes[2].asDynamic().props.title as String)
        assertEquals("42", nodes[2].asDynamic().props["data-id"] as String)
    }

    @Test
    fun textLeavesKeepSiblingOrderAndEvaluateAttributesBeforeContent() {
        val reads = mutableListOf<String>()
        var value = "before"
        fun read(label: String): String {
            reads.add(label)
            return value
        }
        val nodes = RenderFun {
            span { text(read("bare")) }
            div(title = read("attribute")) { text(read("with props")) }
            span { text(read("chained")) }.property("id", "kept")
            value = "after"
        }.buildVNodes()
        assertEquals(listOf("attribute", "bare", "with props", "chained"), reads)
        assertEquals(listOf("span", "div", "span"), nodes.map { it.asDynamic().type as String })
        assertEquals("before", nodes[1].asDynamic().props.title as String)
        assertEquals("kept", nodes[2].asDynamic().props.id as String)
        for (node in nodes) assertEquals("after", node.asDynamic().children as String)
    }

    @Test
    fun bareAndAttributedTextLeavesStayReactiveAndKeepExplicitEmptyNodes(): Promise<Unit> =
        withDomMounted(DomTextLeafHostVue.definition) { host ->
            val span = host.querySelector("span")
            val button = host.querySelector("button")
            assertEquals("toggle", button.title as String)
            assertEquals("&lt;plain&gt;", span.innerHTML as String)
            assertEquals("&lt;plain&gt;", button.innerHTML as String)
            button.click()
            nextTick().then {
                for (node in arrayOf(span, button)) {
                    assertEquals(1, node.childNodes.length as Int)
                    assertEquals(3, node.firstChild.nodeType as Int)
                    assertEquals("", node.textContent as String)
                }
                button.click()
                nextTick()
            }.then {
                assertTrue(span === host.querySelector("span"))
                assertTrue(button === host.querySelector("button"))
                assertEquals("&lt;plain&gt;", span.innerHTML as String)
                assertEquals("&lt;plain&gt;", button.innerHTML as String)
            }
        }

    @Test
    fun generatedPropertiesKeepExplicitFalsyValuesAndAttributeFallbacks() {
        val attributes = mapOf(
            "class" to "fallback", "disabled" to true, "tabindex" to 4, "key" to "fallback",
            "title" to "retained", "data-null" to null,
        )
        val nodes = RenderFun {
            button(className = "", disabled = false, tabIndex = 0, key = 0, attributes = attributes)
            element("custom-button", attributes = attributes)
        }.buildVNodes()
        val props = nodes[0].asDynamic().props
        assertEquals("", props["class"] as String)
        assertFalse(props.disabled as Boolean)
        assertEquals(0, props.tabindex as Int)
        assertEquals(0, nodes[0].asDynamic().key as Int)
        assertEquals("retained", props.title as String)
        assertTrue(props.hasOwnProperty("data-null") as Boolean)
        assertNull(props["data-null"])
        assertEquals("fallback", nodes[1].asDynamic().key as String)
        assertEquals("fallback", nodes[1].asDynamic().props["class"] as String)
    }

    @Test
    fun textAndMixedChildrenCanReplaceEachOther(): Promise<Unit> =
        withDomMounted(DomChildrenHostVue.definition) { host ->
            val paragraph = host.querySelector("p")
            fun advance(): Promise<Unit> {
                host.querySelector("button").click()
                return nextTick()
            }
            assertEquals("&lt;plain&gt;", paragraph.innerHTML as String)
            advance().then {
                assertEquals("before<strong>middle</strong>after", paragraph.innerHTML as String)
                advance()
            }.then {
                assertEquals(1, paragraph.childNodes.length as Int)
                assertEquals(3, paragraph.firstChild.nodeType as Int)
                assertEquals("", paragraph.textContent as String)
                advance()
            }.then {
                assertEquals(0, paragraph.childNodes.length as Int)
                advance()
            }.then {
                assertTrue(paragraph === host.querySelector("p"))
                assertEquals("&lt;plain&gt;", paragraph.innerHTML as String)
            }
        }

    @Test
    fun nativeElementsKeepAttributesTextEventsAndKeyedIdentity(): Promise<Unit> =
        withDomMounted(DomStructureHostVue.definition) { host ->
            val attrs = host.querySelector("#attributes")
            val firstItem = host.querySelector("[data-key='a']")
            assertEquals("<b>plain text</b>", host.querySelector("h1").textContent as String)
            assertNull(host.querySelector("h1 b"))
            assertEquals("page", host.querySelector("main").className as String)
            assertEquals("rgb(10, 20, 30)", host.querySelector("main").style.color as String)
            assertEquals("before", attrs.className as String)
            assertEquals("accessible", attrs.getAttribute("aria-label") as String)
            assertEquals("custom", attrs.getAttribute("data-probe") as String)
            assertEquals("plain-input", host.querySelector("label").htmlFor as String)
            assertEquals("description", host.querySelector("img").alt as String)
            assertEquals("24", host.querySelector("img").getAttribute("width") as String)
            assertEquals(0, host.querySelector("input").childNodes.length as Int)
            assertEquals("yes", host.querySelector("kvui-example").getAttribute("data-custom") as String)
            host.querySelector("#change-dom").click()
            nextTick().then {
                assertEquals("after", attrs.className as String)
                assertTrue(attrs.hidden as Boolean)
                assertNull(attrs.getAttribute("title"))
                assertTrue(host.querySelector("#plain-input").disabled as Boolean)
                assertEquals("click", host.querySelector("#dom-event").textContent as String)
                assertEquals("b", host.querySelector("li").textContent as String)
                assertTrue(firstItem === host.querySelector("li:last-child"))
                val event = js("new Event('submit', { bubbles: true, cancelable: true })")
                host.querySelector("form").dispatchEvent(event)
                assertTrue(event.defaultPrevented as Boolean)
                nextTick()
            }.then {
                assertEquals("submit", host.querySelector("#dom-event").textContent as String)
                host.querySelector("#change-dom").click()
                nextTick()
            }.then {
                assertFalse(attrs.hidden as Boolean)
                assertFalse(host.querySelector("#plain-input").disabled as Boolean)
            }
        }

    @Test
    fun textModelsHandleNullImeNativeEventsAndParentUpdates(): Promise<Unit> =
        withDomMounted(DomTextHostVue.definition) { host ->
            val input = host.querySelector("input")
            val textarea = host.querySelector("textarea")
            fun state(): String = host.querySelector("#text-model").textContent as String
            assertEquals("", input.value as String)
            assertEquals("", textarea.value as String)
            assertFalse(input.hasAttribute("modelValue") as Boolean)
            input.dispatchEvent(js("new Event('compositionstart')"))
            input.value = "中"
            input.dispatchEvent(js("new Event('input', { bubbles: true })"))
            nextTick().then {
                assertEquals("<null>", state())
                assertEquals("1", host.querySelector("#input-events").textContent as String)
                input.value = "中文"
                input.dispatchEvent(js("new Event('compositionend')"))
                nextTick()
            }.then {
                assertEquals("中文", state())
                assertEquals("中文", textarea.value as String)
                textarea.value = "line one\nline two"
                textarea.dispatchEvent(js("new Event('input', { bubbles: true })"))
                nextTick()
            }.then {
                assertEquals("line one\nline two", state())
                host.querySelector("#replace-text").click()
                nextTick()
            }.then {
                assertEquals("parent", input.value as String)
                assertEquals("parent", textarea.value as String)
                host.querySelector("#clear-text").click()
                nextTick()
            }.then {
                assertEquals("", input.value as String)
                assertEquals("", textarea.value as String)
                assertEquals("<null>", state())
            }
        }

    @Test
    fun checkboxRadioAndSelectUseTheirNativeModelSemantics(): Promise<Unit> =
        withDomMounted(DomChoiceHostVue.definition) { host ->
            fun find(id: String): dynamic = host.querySelector("#$id")
            assertFalse(find("bound-checkbox").checked as Boolean)
            assertTrue(find("radio-a").checked as Boolean)
            assertTrue(find("check-a").checked as Boolean)
            assertEquals("first", find("single-select").value as String)
            assertTrue(find("multi-select").options[0].selected as Boolean)
            find("bound-checkbox").click()
            find("radio-b").click()
            find("check-b").click()
            find("single-select").value = "second"
            find("single-select").dispatchEvent(js("new Event('change', { bubbles: true })"))
            find("multi-select").options[1].selected = true
            find("multi-select").dispatchEvent(js("new Event('change', { bubbles: true })"))
            nextTick().then {
                assertEquals("true|b|second|first, second|a, b", find("choice-model").textContent as String)
                assertFalse(find("radio-a").checked as Boolean)
                find("check-a").click()
                nextTick()
            }.then {
                assertEquals("true|b|second|first, second|b", find("choice-model").textContent as String)
                find("reset-choices").click()
                nextTick()
            }.then {
                assertFalse(find("bound-checkbox").checked as Boolean)
                assertTrue(find("radio-a").checked as Boolean)
                assertFalse(find("radio-b").checked as Boolean)
                assertTrue(find("check-a").checked as Boolean)
                assertFalse(find("check-b").checked as Boolean)
                assertEquals("first", find("single-select").value as String)
                assertTrue(find("multi-select").options[0].selected as Boolean)
                assertFalse(find("multi-select").options[1].selected as Boolean)
            }
        }

    @Test
    fun modelModifiersAndExplicitUpdateCallbacksSurviveRenders(): Promise<Unit> =
        withDomMounted(DomModifiersHostVue.definition) { host ->
            fun state(): String = host.querySelector("#modifier-model").textContent as String
            val lazy = host.querySelector("#lazy-text")
            val numeric = host.querySelector("#numeric-text")
            val direct = host.querySelector("#direct-text")
            lazy.value = "  trimmed  "
            lazy.dispatchEvent(js("new Event('input')"))
            nextTick().then {
                assertEquals("seed|2|true|direct", state())
                lazy.dispatchEvent(js("new Event('change')"))
                numeric.value = "12.5"
                numeric.dispatchEvent(js("new Event('input')"))
                direct.value = "typed"
                direct.dispatchEvent(js("new Event('input')"))
                nextTick()
            }.then {
                assertEquals("trimmed|12.5|true|old:typed", state())
                assertEquals("trimmed", lazy.value as String)
                host.querySelector("#replace-handler").click()
                nextTick()
            }.then {
                direct.value = "again"
                direct.dispatchEvent(js("new Event('input')"))
                numeric.value = ""
                numeric.dispatchEvent(js("new Event('input')"))
                nextTick()
            }.then {
                assertEquals("trimmed||false|new:again", state())
            }
        }

    @Test
    fun invalidNativeContentAndFileModelsAreRejected() {
        assertFailsWith<IllegalArgumentException> { RenderFun { element("  ") }.buildVNodes() }
        assertFailsWith<IllegalArgumentException> { RenderFun { element("img") { text("invalid") } }.buildVNodes() }
        assertFailsWith<IllegalArgumentException> { RenderFun { input(type = "file", modelValue = provided("")) }.buildVNodes() }
        assertFailsWith<IllegalArgumentException> {
            RenderFun { input(attributes = mapOf("type" to "FILE"), modelValue = provided("")) }.buildVNodes()
        }
        assertFailsWith<IllegalArgumentException> { RenderFun { input(onUpdateModelValue = {}) }.buildVNodes() }
    }
}

private fun withDomMounted(definition: VueComponentType, assertions: (dynamic) -> Promise<Unit>): Promise<Unit> {
    val host = document.createElement("div")
    document.body.appendChild(host)
    val app = createApp(definition.vue)
    fun cleanup() { app.unmount(); host.remove() }
    val result = try { app.mount(host); assertions(host) } catch (error: Throwable) { cleanup(); throw error }
    return result.then(onFulfilled = { cleanup() }, onRejected = { error -> cleanup(); throw error })
}
