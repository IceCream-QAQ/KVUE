package com.IceCreamQAQ.KVUE.vdom.knode

import com.IceCreamQAQ.KVUE.vue.VNode
import com.IceCreamQAQ.KVUE.vue.createTextVNode

class StringKNode(internal val str: String) : KNode {

    override fun buildVNode(): VNode = createTextVNode(str)

}
