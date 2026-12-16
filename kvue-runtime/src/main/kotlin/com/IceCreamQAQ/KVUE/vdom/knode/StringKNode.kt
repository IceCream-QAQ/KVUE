package com.IceCreamQAQ.KVUE.vdom.knode

import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.createTextVNode

/** A captured text value can also serve as a native element's entire content. */
class StringKNode(internal val str: String) : KNode, RenderFun {
    override fun buildVNode(): VNode = createTextVNode(str)

    // Used when another slot is appended and the text becomes one of several children.
    override fun RenderGroup.invoke() = addElement(this@StringKNode)
}
