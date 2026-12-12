package com.IceCreamQAQ.KVUE.vdom.knode

import com.IceCreamQAQ.KVUE.vue.VNode

interface KNode {
    fun buildVNode(): VNode
}