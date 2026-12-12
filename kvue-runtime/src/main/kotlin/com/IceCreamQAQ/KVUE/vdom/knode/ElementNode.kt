package com.IceCreamQAQ.KVUE.vdom.knode

import com.IceCreamQAQ.KVUE.VueComponentType
import com.IceCreamQAQ.KVUE.`fun`.toJavaScriptObject
import com.IceCreamQAQ.KVUE.vdom.SlotContent
import com.IceCreamQAQ.KVUE.vdom.SlotScope
import com.IceCreamQAQ.KVUE.vdom.buildSlotVNodes
import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.Directive
import com.IceCreamQAQ.KVUE.vue.createVNode
import com.IceCreamQAQ.KVUE.vue.withDirectives

open class ElementNode(
    private val type: dynamic
) : KNode {

    private val properties = linkedMapOf<String, Any?>()
    private var callbackProps: MutableMap<String, MutableList<Any>>? = null
    private val children = linkedMapOf<String, MutableList<(Any?) -> Array<VNode>>>()
    private val directives = mutableListOf<Array<Any?>>()

    fun property(name: String, value: Any?) {
        callbackProps?.remove(name)
        properties[name] = value
    }

    /** A function prop can be called directly by JS. It must stay a single callable. */
    fun appendCallback(name: String, handler: Any) {
        val callbacks = callbackProps ?: mutableMapOf<String, MutableList<Any>>().also { callbackProps = it }
        val handlers = callbacks.getOrPut(name) {
            val previous = properties[name]
            if (previous != null && jsTypeOf(previous) == "function") mutableListOf(previous) else mutableListOf()
        }
        if (handlers.any { it === handler }) return
        handlers += handler
        val functions = handlers.toTypedArray()
        properties[name] = if (functions.size == 1) handler else
            js("(function () { for (var i = 0; i < functions.length; i++) functions[i].apply(this, arguments); })")
    }

    /** Listeners belong to this render's node; repeated registrations preserve their order. */
    fun listener(name: String, callback: Any) {
        if (callbackProps?.containsKey(name) == true) return appendCallback(name, callback)
        val previous = properties[name]
        if (previous === callback) return
        properties[name] = when (previous) {
            null -> callback
            is Array<*> -> if (previous.any { it === callback }) previous else previous + callback
            else -> arrayOf(previous, callback)
        }
    }

    fun mergeProperty(name: String, value: Any?) {
        val merged = com.IceCreamQAQ.KVUE.vue.mergeProps(properties.toJavaScriptObject(), com.IceCreamQAQ.KVUE.`fun`.jso(name to value))
        properties[name] = merged[name]
    }

    fun componentRef(target: com.IceCreamQAQ.KVUE.ComponentRef<*>) {
        val previous = properties["ref"]
        require(previous == null || previous === target.callback) { "A component node can have only one instance ref." }
        properties["ref"] = target.callback
    }

    open fun slot(name: String, renderFun: SlotContent<SlotScope>): ElementNode = slot(name, ::SlotScope, renderFun)

    open fun <S : SlotScope> slot(name: String, factory: (Any?) -> S, content: SlotContent<S>): ElementNode {
        children.getOrPut(name) { mutableListOf() }.add { props -> content.buildSlotVNodes(props, factory) }
        return this
    }

    /** Applied while the VNode is built inside Vue's current render context. */
    fun directive(
        directive: Directive,
        value: Any? = null,
        argument: String? = null,
        modifiers: Map<String, Boolean> = emptyMap(),
    ) {
        directives.add(arrayOf(directive, value, argument, modifiers.toJavaScriptObject()))
    }

    override fun buildVNode(): VNode {
        val nodeType = if (type is VueComponentType) type.vue else type
        val arrayChildren = nodeType === com.IceCreamQAQ.KVUE.vue.Fragment || nodeType === com.IceCreamQAQ.KVUE.vue.Teleport
        val vueChildren: dynamic = if (nodeType is String || arrayChildren) {
            check(children.keys.all { it == "default" }) { "Elements, Fragment and Teleport only accept default content." }
            children["default"]?.flatMap { it(null).asList() }?.toTypedArray()
                ?: if (arrayChildren) emptyArray<VNode>() else null
        } else if (children.isEmpty()) {
            // Vue force-updates a component whenever render-function children are present, even an
            // empty slot object. Without slots, unchanged props let a parent render skip the child.
            null
        } else {
            children.mapValues { (_, blocks) ->
                { props: Any? -> blocks.flatMap { it(props).asList() }.toTypedArray() }
            }.toJavaScriptObject()
        }
        val vnode = createVNode(
            nodeType,
            properties.toJavaScriptObject(),
            vueChildren,
        )
        return if (directives.isEmpty()) vnode else withDirectives(vnode, directives.toTypedArray())
    }

}
