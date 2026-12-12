package demo

import demo.elementplus.ElButton
import demo.elementplus.ElCard
import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.Emit
import com.IceCreamQAQ.KVUE.annotation.Expose
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.kvui.*

@VueComponent
class GreetingCard : Component() {
    @Prop
    private val name by property("朋友")

    @Emit
    private val reset: () -> Unit by event()

    @Emit(name = "update:name")
    private val updateName: (String) -> Unit by event()

    @Expose
    fun greet(value: String) { updateName(value) }

    override val body = RenderFun {
        ElCard(header = "05 / Kotlin class 组件", shadow = "never") {
            div(className = "greeting-row") {
                div {
                    h2 { text("你好，${name.ifBlank { "朋友" }}。") }
                    p(className = "muted") { text("name 通过 bindName 双向同步，reset 事件单独处理。") }
                }
                div(className = "button-row") {
                    ElButton(plain = true, onClick = { updateName("KVUE") }) { text("名字设为 KVUE") }
                    ElButton(plain = true, onClick = { reset() }) { text("从子组件重置") }
                }
            }
        }
    }
}
