package com.IceCreamQAQ.KVUE.vdom.knode

import com.IceCreamQAQ.KVUE.VueComponentType
import com.IceCreamQAQ.KVUE.`fun`.toJavaScriptObject
import com.IceCreamQAQ.KVUE.vdom.SlotContent
import com.IceCreamQAQ.KVUE.vdom.SlotScope
import com.IceCreamQAQ.KVUE.vdom.buildSlotVNodes
import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.Directive
import com.IceCreamQAQ.KVUE.vue.createVNode
import com.IceCreamQAQ.KVUE.vue.mergeProps
import com.IceCreamQAQ.KVUE.vue.withDirectives

private typealias SlotBlock = (Any?) -> Array<VNode>

private fun List<SlotBlock>.renderSlot(props: Any?): Array<VNode> =
    if (size == 1) first()(props) else flatMap { it(props).asList() }.toTypedArray()

private fun SlotContent<SlotScope>.nativeChildren(): dynamic {
    if (this is StringKNode) return nativeTextChildren(str)
    val scope = SlotScope(null)
    with(this) { scope.invoke() }
    val child = scope.singleChild
    // Keep an explicit empty Text node. Vue would otherwise omit it on mount.
    if (child is StringKNode && child.str.isNotEmpty()) return child.str
    return scope.buildChildren()
}

// Attribute names are data, including names inherited from Object.prototype.
private fun writeNativeProp(props: dynamic, name: String, value: Any?) {
    if (name == "__proto__") {
        js("Object.defineProperty(props, name, {value: value, writable: true, enumerable: true, configurable: true})")
    } else {
        props[name] = value
    }
}

private fun copyNativeProps(props: dynamic): dynamic {
    val copy = js("({})")
    for (name in js("Object.keys")(props).unsafeCast<Array<String>>()) {
        writeNativeProp(copy, name, props[name])
    }
    return copy
}

open class ElementNode(
    private val type: dynamic
) : KNode {

    private var componentProps: MutableMap<String, Any?>? = null
    private var nativeProps: dynamic = null
    private var nativePropsShared = false
    private var callbackProps: MutableMap<String, MutableList<Any>>? = null
    private var nativeContent: SlotContent<SlotScope>? = null
    private var slots: MutableMap<String, MutableList<SlotBlock>>? = null
    private var directives: MutableList<Array<Any?>>? = null

    private fun readProperty(name: String): Any? {
        val props = nativeProps ?: return componentProps?.get(name)
        return if (js("Object.prototype.hasOwnProperty.call(props, name)")) props[name] else null
    }

    private fun writeProperty(name: String, value: Any?) {
        if (type !is String) {
            val props = componentProps ?: linkedMapOf<String, Any?>().also { componentProps = it }
            props[name] = value
            return
        }
        // A later chained mutation must not change a VNode already handed to Vue.
        if (nativePropsShared) {
            nativeProps = copyNativeProps(nativeProps)
            nativePropsShared = false
        } else if (nativeProps == null) {
            nativeProps = js("({})")
        }
        writeNativeProp(nativeProps, name, value)
    }

    private fun vnodeProps(): dynamic {
        val props = nativeProps ?: return componentProps?.toJavaScriptObject() ?: js("({})")
        // Vue normalizes non-string classes and object styles in place. Keep the original
        // inputs for a second build, but pass ordinary native props directly to Vue.
        val classes = props["class"]
        val style = props.style
        if (nativePropsShared || (classes != null && classes !is String) ||
            (style != null && jsTypeOf(style) == "object")) {
            return copyNativeProps(props)
        }
        nativePropsShared = true
        return props
    }

    fun property(name: String, value: Any?) {
        callbackProps?.remove(name)
        writeProperty(name, value)
    }

    /** A function prop can be called directly by JS. It must stay a single callable. */
    fun appendCallback(name: String, handler: Any) {
        val callbacks = callbackProps ?: mutableMapOf<String, MutableList<Any>>().also { callbackProps = it }
        val handlers = callbacks.getOrPut(name) {
            val previous = readProperty(name)
            if (previous != null && jsTypeOf(previous) == "function") mutableListOf(previous) else mutableListOf()
        }
        if (handlers.any { it === handler }) return
        handlers += handler
        val functions = handlers.toTypedArray()
        val callback = if (functions.size == 1) handler else
            js("(function () { for (var i = 0; i < functions.length; i++) functions[i].apply(this, arguments); })")
        writeProperty(name, callback)
    }

    /** Listeners belong to this render's node; repeated registrations preserve their order. */
    fun listener(name: String, callback: Any) {
        if (callbackProps?.containsKey(name) == true) return appendCallback(name, callback)
        val previous = readProperty(name)
        if (previous === callback) return
        val listener = when (previous) {
            null -> callback
            is Array<*> -> if (previous.any { it === callback }) previous else previous + callback
            else -> arrayOf(previous, callback)
        }
        writeProperty(name, listener)
    }

    fun mergeProperty(name: String, value: Any?) {
        // Only this key participates in the merge. Other attributes may have inherited names.
        if (name == "__proto__") return writeProperty(name, value)
        val current = js("({})")
        current[name] = readProperty(name)
        val extra = js("({})")
        extra[name] = value
        writeProperty(name, mergeProps(current, extra)[name])
    }

    fun componentRef(target: com.IceCreamQAQ.KVUE.ComponentRef<*>) {
        val previous = readProperty("ref")
        require(previous == null || previous === target.callback) { "A component node can have only one instance ref." }
        writeProperty("ref", target.callback)
    }

    open fun slot(name: String, renderFun: SlotContent<SlotScope>): ElementNode {
        // A native tag usually has just one block. Keep it lazy until buildVNode().
        if (type is String && name == "default" && nativeContent == null && slots == null) {
            nativeContent = renderFun
            return this
        }
        return slot(name, ::SlotScope, renderFun)
    }

    open fun <S : SlotScope> slot(name: String, factory: (Any?) -> S, content: SlotContent<S>): ElementNode {
        val blocks = slots ?: linkedMapOf<String, MutableList<SlotBlock>>().also { slots = it }
        // A second declaration must append after the original block, including custom scopes.
        nativeContent?.let { first ->
            blocks["default"] = mutableListOf<SlotBlock>({ props -> first.buildSlotVNodes(props, ::SlotScope) })
            nativeContent = null
        }
        blocks.getOrPut(name) { mutableListOf() }.add { props -> content.buildSlotVNodes(props, factory) }
        return this
    }

    /** Applied while the VNode is built inside Vue's current render context. */
    fun directive(
        directive: Directive,
        value: Any? = null,
        argument: String? = null,
        modifiers: Map<String, Boolean> = emptyMap(),
    ) {
        val bindings = directives ?: mutableListOf<Array<Any?>>().also { directives = it }
        bindings.add(arrayOf(directive, value, argument, modifiers.toJavaScriptObject()))
    }

    override fun buildVNode(): VNode {
        // Skip Kotlin/JS interface lookups for native tag names.
        val nodeType = if (type !is String && type is VueComponentType) type.vue else type
        val arrayChildren = nodeType === com.IceCreamQAQ.KVUE.vue.Fragment || nodeType === com.IceCreamQAQ.KVUE.vue.Teleport
        val content = nativeContent
        val children = slots
        val vueChildren: dynamic = when {
            content != null -> content.nativeChildren()
            // An empty slots object would force Vue to update a component with unchanged props.
            children == null -> if (arrayChildren) emptyArray<VNode>() else null
            nodeType is String || arrayChildren -> {
                check(children.size == 1 && "default" in children) {
                    "Elements, Fragment and Teleport only accept default content."
                }
                children.getValue("default").renderSlot(null)
            }
            else -> children.mapValues { (_, blocks) ->
                { props: Any? -> blocks.renderSlot(props) }
            }.toJavaScriptObject()
        }
        val vnode = createVNode(nodeType, vnodeProps(), vueChildren)
        return directives?.let { withDirectives(vnode, it.toTypedArray()) } ?: vnode
    }

}
