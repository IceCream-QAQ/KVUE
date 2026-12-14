package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
class Counter : Component() {
    private var count by ref(0)

    override val body = RenderFun {
        button(onClick = { count-- }) { text("−") }
        span { text("$count") }
        button(onClick = { count++ }) { text("+") }
    }
}
