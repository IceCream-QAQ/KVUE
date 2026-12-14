@file:OptIn(ExperimentalJsExport::class)

package demo.playground

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.text
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
import com.IceCreamQAQ.KVUE.vue.Directive

// The editor supplies a new render function, not substitutions into a demo.
external interface Program {
    fun render(): Array<dynamic>
}

@VueComponent
class PlaygroundView : Component() {
    @Prop(required = true)
    private val program: Program by property()

    override val body = RenderFun { emitNodes(program.render()) }
}

private fun keys(value: dynamic): Array<String> = js("Object.keys")(value).unsafeCast<Array<String>>()

private fun RenderGroup.emitNodes(nodes: Array<dynamic>) {
    for (node in nodes) {
        if (jsTypeOf(node) == "string") {
            text(node.unsafeCast<String>())
            continue
        }
        val el = ElementNode(node.type)
        for (key in keys(node.props)) el.property(key, node.props[key])
        if (node.directive != null) el.directive(node.directive.unsafeCast<Directive>(), node.value)
        for (key in keys(node.slots)) {
            val slot = node.slots[key]
            el.slot(key) { emitNodes(slot(slotProps).unsafeCast<Array<dynamic>>()) }
        }
        addElement(el)
    }
}

@JsExport
fun playgroundHost(): dynamic = PlaygroundViewVue.definition.vue
