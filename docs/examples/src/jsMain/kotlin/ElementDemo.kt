package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import demo.elementplus.*

@VueComponent
class ElementDemo : Component() {
    private var name by ref("KVUE")
    private var enabled by ref(true)
    private var count by ref(0)

    override val body = RenderFun {
        ElCard(header = "Element Plus", shadow = "never") {
            ElInput(vModel = name, placeholder = "输入名字", clearable = true)
            ElSwitch(
                modelValue = enabled,
                onUpdateModelValue = { if (it is Boolean) enabled = it },
            )
            if (enabled) p { text("你好，$name！") }
            ElButton(type = "primary", onClick = { count++ }) {
                text("点击了 $count 次")
            }
            ElButton(onClick = { count = 0 }) { text("重置") }
        }
    }
}
