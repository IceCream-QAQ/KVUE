package com.IceCreamQAQ.KVUE

import com.IceCreamQAQ.KVUE.`fun`.toJavaScriptObject
import com.IceCreamQAQ.KVUE.reactive.EventValue
import com.IceCreamQAQ.KVUE.reactive.PropertyValue
import com.IceCreamQAQ.KVUE.reactive.RefValue
import com.IceCreamQAQ.KVUE.reactive.ReadonlyRef
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.SlotContent
import com.IceCreamQAQ.KVUE.vdom.SlotScope
import com.IceCreamQAQ.KVUE.vdom.buildVNodes
import com.IceCreamQAQ.KVUE.vue.VNode

abstract class Component {
    internal val instanceContext = ComponentConstruction.requireContext()

    val vueProps: dynamic get() = instanceContext.props

    fun <T> ref(value: T): RefValue<T> = com.IceCreamQAQ.KVUE.ref(value)

    fun <T> shallowRef(value: T): RefValue<T> = com.IceCreamQAQ.KVUE.shallowRef(value)

    fun <T> computed(getter: () -> T): ReadonlyRef<T> = com.IceCreamQAQ.KVUE.computed(getter)

    fun <T> computed(get: () -> T, set: (T) -> Unit): RefValue<T> = com.IceCreamQAQ.KVUE.computed(get, set)

    fun <T> property(defaultValue: T): PropertyValue<T> = PropertyValue(defaultValue)

    fun <T> property(): PropertyValue<T> = PropertyValue()

    fun <F> event(): EventValue<F> = EventValue()

    abstract val body: RenderFun

    /** Keep the positional slot(name, map, fallback) form without accepting slot(name) { ... }. */
    protected fun RenderGroup.slot(name: String, arguments: Map<String, Any?>, fallback: RenderFun? = null) =
        slot(name, fallback, arguments)

    /** Keeping props last reserves a trailing lambda for child slot declarations. */
    protected fun RenderGroup.slot(
        name: String = "default",
        fallback: RenderFun? = null,
        props: Map<String, Any?> = emptyMap(),
    ) {
        val slotFunction = instanceContext.setupContext.slots[name]
        val nodes = if (jsTypeOf(slotFunction) == "function")
            slotFunction(props.toJavaScriptObject()).unsafeCast<Array<VNode>>() else emptyArray()
        if (fallback == null || nodes.any(::hasSlotContent)) nodes.forEach(::addVNode)
        else fallback.buildVNodes().forEach(::addVNode)
    }

    /** Keeps a misplaced slot declaration from resolving to this component's own slot outlet. */
    @Deprecated(
        "slot(name) { ... } declares a slot for a child component and must be written directly in that " +
            "component's content block. Call slot(name) without a block to render this component's own slot.",
        level = DeprecationLevel.ERROR,
    )
    protected fun RenderGroup.slot(name: String, content: SlotContent<SlotScope>): Unit =
        error("Slot '$name' must be declared directly in component content.")
}

/** Like Vue's slot fallback check, comments and empty fragments do not count as content. */
private fun hasSlotContent(node: VNode): Boolean = when (node.asDynamic().type) {
    com.IceCreamQAQ.KVUE.vue.Comment -> false
    com.IceCreamQAQ.KVUE.vue.Fragment -> {
        val children: dynamic = node.asDynamic().children
        children is Array<*> && children.unsafeCast<Array<VNode>>().any(::hasSlotContent)
    }
    else -> true
}
