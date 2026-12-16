package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
class Greeting : Component() {
    private var name by ref("Kotlin")

    override val body = RenderFun {
        input(vModel = name, placeholder = "输入名字")
        span(content = "你好，$name！")
    }
}
