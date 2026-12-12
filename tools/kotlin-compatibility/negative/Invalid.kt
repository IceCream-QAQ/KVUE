package sample

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import sample.controls.Picker
import sample.controls.ScalarEditor

class MissingDefault : Component() {
    @Prop private val title by property<String>()
    override val body = RenderFun {}
}

fun invalid(group: RenderGroup, show: Boolean) {
    var text = "old"
    group.ScalarEditor(vModel = text)
    group.ScalarEditor(width = false)
    group.Picker(entries = emptyArray(), modelValue = "value") {
        if (show) slots.item {}
    }
}
