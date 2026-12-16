package com.IceCreamQAQ.KVUE.vdom.knode

import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.createTextVNode
import com.IceCreamQAQ.KVUE.vue.createVNode

// Vue skips an empty string on mount. Preserve the explicit Text node produced by text("").
internal fun nativeTextChildren(value: String): dynamic =
    if (value.isEmpty()) arrayOf(createTextVNode(value)) else value

/** Compiler entry point for a supplied, statically named KVUI parameter. */
@PublishedApi
internal fun textElementProp(props: Any?, name: String, value: Any?): Any? {
    if (value == null) return props
    val result: dynamic = props ?: js("({})")
    result[name] = value
    return result
}

/** Compiler entry point. Attributes are evaluated now, text only when the group builds its children. */
@PublishedApi
internal fun emitTextElement(group: RenderGroup, tag: String, props: Any?, read: () -> String) {
    group.addElement(TextElement(tag, props, read))
}

private class TextElement(
    private val tag: String,
    private val props: Any?,
    private val read: () -> String,
) : KNode {
    private var built = false

    override fun buildVNode(): VNode {
        val children = nativeTextChildren(read())
        val attributes: dynamic = when {
            props == null -> js("({})")
            built -> js("Object.assign")(js("({})"), props)
            else -> props
        }
        built = true
        return createVNode(tag, attributes, children)
    }
}
