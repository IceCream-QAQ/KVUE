package com.IceCreamQAQ.KVUE

import com.IceCreamQAQ.KVUE.fixtures.CounterHostVue
import com.IceCreamQAQ.KVUE.fixtures.BindingHostVue
import com.IceCreamQAQ.KVUE.fixtures.DefaultsHostVue
import com.IceCreamQAQ.KVUE.fixtures.EmptyComponent
import com.IceCreamQAQ.KVUE.fixtures.FailingComponentVue
import com.IceCreamQAQ.KVUE.fixtures.SlotHostVue
import com.IceCreamQAQ.KVUE.fixtures.SlotProbe
import com.IceCreamQAQ.KVUE.fixtures.InlineSlotHostVue
import com.IceCreamQAQ.KVUE.fixtures.InlineSlotProbe
import com.IceCreamQAQ.KVUE.fixtures.MissingDefaultHostVue
import com.IceCreamQAQ.KVUE.fixtures.RenderProbe
import com.IceCreamQAQ.KVUE.fixtures.RerenderHostVue
import com.IceCreamQAQ.KVUE.fixtures.ScopedSlotSourceVue
import com.IceCreamQAQ.KVUE.`fun`.jso
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.createApp
import com.IceCreamQAQ.KVUE.vue.h
import com.IceCreamQAQ.KVUE.vue.nextTick

private external val document: dynamic

class ComponentRuntimeTest {
    @Test
    fun inlineNamedSlotsStayIndependentFromLazyDefaultContent(): Promise<Unit> {
        InlineSlotProbe.defaults = 0
        return withMounted(InlineSlotHostVue.definition) { host ->
            fun text(selector: String) = host.querySelector(selector).textContent as String
            assertEquals("head:first", text("[data-inline-header]"))
            assertEquals("foot:first", text("[data-inline-footer]"))
            assertEquals("extra", text("[data-inline-extra]"))
            assertNull(host.querySelector("[data-inline-default]"))
            assertEquals(0, InlineSlotProbe.defaults)
            host.querySelector("[data-inline-rename]").click()
            nextTick().then {
                assertEquals("head:second", text("[data-inline-header]"))
                assertEquals("foot:second", text("[data-inline-footer]"))
                assertEquals(0, InlineSlotProbe.defaults)
                host.querySelector("[data-inline-show]").click()
                nextTick()
            }.then {
                assertEquals("body:second", text("[data-inline-default]"))
                assertEquals("HEADER", host.querySelector("[data-inline-html]").tagName as String)
                assertTrue(InlineSlotProbe.defaults > 0)
                host.querySelector("[data-inline-ping]").click()
                nextTick()
            }.then {
                assertEquals("1", text("[data-inline-pings]"))
            }
        }
    }

    @Test
    fun bindingsSynchronizeRequiredNullableAndNamedPropsInBothDirections(): Promise<Unit> =
        withMounted(BindingHostVue.definition) { host ->
            fun child() = host.querySelector("[data-bound-child]")
            fun parent() = host.querySelector("[data-bound-parent]").textContent as String
            assertEquals("null|false", parent())
            child().click()
            nextTick().then {
                assertEquals("updated|true", parent())
                assertEquals("updated|true", child().textContent as String)
                child().click()
                nextTick()
            }.then {
                assertEquals("null|false", parent())
                host.querySelector("[data-bound-change-parent]").click()
                nextTick()
            }.then {
                assertEquals("parent|true", child().textContent as String)
            }
        }

    @Test
    fun generatedDslPreservesInstanceStatePropsEventsAndSlots(): Promise<Unit> =
        withMounted(CounterHostVue.definition) { host ->
            fun text(selector: String): String = host.querySelector(selector).textContent as String
            fun click(selector: String) { host.querySelector(selector).click() }

            assertEquals("left:2:1", text("[data-counter='left']"))
            assertEquals("right:10:1", text("[data-counter='right']"))
            assertEquals("first", text("[data-slot='left']"))
            assertEquals("header", text("[data-header='left']"))
            click("[data-counter='left']")
            nextTick().then {
                assertEquals("left:3:1", text("[data-counter='left']"))
                assertEquals("right:10:1", text("[data-counter='right']"))
                assertEquals("old:left:3", text("[data-event]"))
                assertEquals("3", text("[data-model]"))
                click("[data-action='step']")
                click("[data-action='handler']")
                click("[data-action='slot']")
                nextTick()
            }.then {
                assertEquals("left:3:5", text("[data-counter='left']"))
                assertEquals("second", text("[data-slot='left']"))
                click("[data-counter='left']")
                click("[data-counter='right']")
                nextTick()
            }.then {
                assertEquals("new:left:8", text("[data-event]"))
                assertEquals("8", text("[data-model]"))
                assertEquals("right:11:1", text("[data-counter='right']"))
                click("[data-action='toggle']")
                nextTick()
            }.then {
                assertNull(host.querySelector("[data-counter='left']"))
                assertEquals("right:11:1", text("[data-counter='right']"))
                click("[data-action='toggle']")
                nextTick()
            }.then {
                assertEquals("left:2:5", text("[data-counter='left']"))
                assertEquals("right:11:1", text("[data-counter='right']"))
                click("[data-reset='left']")
                nextTick()
            }.then {
                assertEquals("1", text("[data-resets]"))
            }
        }

    @Test
    fun optionalPropsDistinguishOmissionNullAndFalsyValues(): Promise<Unit> =
        withMounted(DefaultsHostVue.definition) { host ->
            fun text(selector: String): String = host.querySelector(selector).textContent as String

            assertEquals("fallback|null", text("[data-nullable='omitted']"))
            assertEquals("null|null", text("[data-nullable='null']"))
            assertEquals("custom|present", text("[data-nullable='value']"))
            assertEquals("default:7:1", text("[data-counter='default']"))
            assertEquals("zero:0:0", text("[data-counter='zero']"))
            assertEquals("empty", text("[data-empty]"))
            assertEquals("inherited", text("[data-inherited]"))
            host.querySelector("[data-counter='zero']").click()
            nextTick().then { assertEquals("zero:0:0", text("[data-counter='zero']")) }
        }

    @Test
    fun slotsAreNotEvaluatedUntilTheChildInvokesThem(): Promise<Unit> {
        SlotProbe.calls = 0
        return withMounted(SlotHostVue.definition) { host ->
            assertEquals(0, SlotProbe.calls)
            host.querySelector("[data-action='unrelated']").click()
            nextTick().then {
                assertEquals(0, SlotProbe.calls)
                host.querySelector("[data-action='show']").click()
                nextTick()
            }.then {
                assertTrue(SlotProbe.calls > 0)
                assertEquals("lazy", host.querySelector("[data-lazy]").textContent as String)
            }
        }
    }

    @Test
    fun childrenWithoutContentSkipUnrelatedParentRenders(): Promise<Unit> {
        RenderProbe.renders.clear()
        return withMounted(RerenderHostVue.definition) { host ->
            fun text(selector: String): String = host.querySelector(selector).textContent as String
            fun click(action: String) { host.querySelector("[data-rerender-action='$action']").click() }

            assertEquals(mapOf("plain" to 1, "content" to 1, "optional" to 1), RenderProbe.renders.toMap())
            click("tick")
            nextTick().then {
                assertEquals("tick:1", text("[data-rerender-tick]"))
                assertEquals(1, RenderProbe.renders["plain"])
                assertEquals(1, RenderProbe.renders["optional"])
                click("toggle")
                nextTick()
            }.then {
                assertEquals("optional:first", text("[data-render-counter='optional']"))
                click("label")
                nextTick()
            }.then {
                assertEquals("content:second", text("[data-render-counter='content']"))
                assertEquals("optional:second", text("[data-render-counter='optional']"))
                click("toggle")
                nextTick()
            }.then {
                assertEquals("", text("[data-render-counter='optional']"))
                assertEquals(1, RenderProbe.renders["plain"])
            }
        }
    }

    @Test
    fun slotOutletsPassPropsAsPlainObjects() {
        var itemProps: dynamic = null
        var defaultProps: dynamic = null
        // A plain Vue parent, as a template would compile it, receives the scoped slot props.
        val parent = jso("render" to {
            h(ScopedSlotSourceVue.definition.vue, null, jso(
                "item" to { props: dynamic -> itemProps = props; emptyArray<VNode>() },
                "default" to { props: dynamic -> defaultProps = props; emptyArray<VNode>() },
            ))
        })
        val host = document.createElement("div")
        document.body.appendChild(host)
        val app = createApp(parent)
        try {
            app.mount(host)
            assertEquals("first", itemProps.label as String)
            assertEquals(0, itemProps.index as Int)
            // Like Vue's renderSlot, omitted props are an empty object, so parents can destructure them.
            assertEquals(0, js("Object.keys")(defaultProps).length as Int)
        } finally {
            app.unmount()
            host.remove()
        }
    }

    @Test
    fun optionalPropsWithoutDefaultsReportTheMissingDefault() {
        val host = document.createElement("div")
        document.body.appendChild(host)
        val app = createApp(MissingDefaultHostVue.definition.vue)
        var captured: Throwable? = null
        // A handled error lets Vue finish the render; an escaping one would leave its rendering state behind.
        app.config.errorHandler = { error, _, _ -> captured = error as? Throwable }
        try {
            app.mount(host)
            assertTrue(captured is IllegalStateException, captured.toString())
            assertEquals(
                "Optional prop 'title' has no default value. Use property(default), or mark it @Prop(required = true).",
                captured?.message,
            )
        } finally {
            app.unmount()
            host.remove()
        }
    }

    @Test
    fun failedConstructionDoesNotLeakTheInstanceContext() {
        val error = assertFailsWith<IllegalStateException> {
            FailingComponentVue.definition.vue.setup(jso(), jso())
        }
        assertEquals("Expected constructor failure", error.message)
        val directConstruction = assertFailsWith<IllegalStateException> { EmptyComponent() }
        assertTrue(directConstruction.message.orEmpty().contains("generated RenderGroup"))
    }
}

internal fun withMounted(
    definition: ComponentDefinition<*>,
    assertions: (dynamic) -> Promise<Unit>,
): Promise<Unit> {
    val host = document.createElement("div")
    document.body.appendChild(host)
    val app = createApp(definition.vue)
    fun cleanup() {
        app.unmount()
        host.remove()
    }
    val result = try {
        app.mount(host)
        assertions(host)
    } catch (error: Throwable) {
        cleanup()
        throw error
    }
    return result.then(
        onFulfilled = { cleanup() },
        onRejected = { error -> cleanup(); throw error },
    )
}
