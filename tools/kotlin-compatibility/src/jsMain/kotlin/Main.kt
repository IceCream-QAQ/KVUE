package sample

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.text
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import sample.controls.Picker
import sample.controls.PickerEntry

@VueComponent
class NativePanel : Component() {
    @Prop private val title by property("init")
    override val body = RenderFun { text(title) }
}

fun main() {
    val group = RenderGroup()
    val item = PickerEntry("city", "BJ")
    var selected = "old"
    var log = ""
    val node = group.Picker(entries = arrayOf(item), vModel = selected) {
        slots.item {
            val label: String = entry.label
            val code: String = value
            check(entry === item)
            log = label + code
            text(log)
        }
    }.buildVNode().asDynamic()
    check(node.props.modelValue == "old")
    node.props["onUpdate:modelValue"]("BJ")
    check(selected == "BJ")
    val args: dynamic = js("({})")
    args.entry = item
    args.value = selected
    check(log.isEmpty())
    node.children.item(args)
    check(log == "cityBJ")
    check(group.NativePanel(title = "test").buildVNode().asDynamic().props.title == "test")
    println("KVUE consumer passed")
}
