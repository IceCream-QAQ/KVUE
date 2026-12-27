package com.IceCreamQAQ.KVUE.vdom

import com.IceCreamQAQ.KVUE.vdom.knode.KNode
import com.IceCreamQAQ.KVUE.vue.VNode

@DslMarker
annotation class KVueDsl

@KVueDsl
open class RenderGroup {
    /** Append a reusable block to this render pass without creating another group. */
    fun render(content: RenderFun?) {
        if (content != null) with(content) { this@RenderGroup.invoke() }
    }

    // A group holds either a single node or a list, never both. Most text blocks stop at one.
    internal var singleChild: KNode? = null
        private set
    private var children: MutableList<KNode>? = null

    fun addElement(element: KNode) {
        val nodes = children
        val first = singleChild
        when {
            nodes != null -> nodes.add(element)
            first == null -> singleChild = element
            else -> {
                children = mutableListOf(first, element)
                singleChild = null
            }
        }
    }

    fun addVNode(vnode: VNode) {
        addElement(object : KNode {
            override fun buildVNode(): VNode = vnode
        })
    }

    internal fun appendTo(target: RenderGroup) {
        singleChild?.let(target::addElement)
        children?.forEach(target::addElement)
    }

    internal fun buildChildren(): Array<VNode> {
        val nodes = children ?: return singleChild?.let { arrayOf(it.buildVNode()) } ?: emptyArray()
        return Array(nodes.size) { nodes[it].buildVNode() }
    }
}
