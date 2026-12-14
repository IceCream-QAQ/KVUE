package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
class Cart : Component() {
    private var quantity by ref(1)
    private val total by computed { quantity * 12 }

    override val body = RenderFun {
        button(disabled = quantity == 1, onClick = { quantity-- }) { text("−") }
        span { text("$quantity 杯") }
        button(onClick = { quantity++ }) { text("+") }
        strong { text("合计 ¥$total") }
    }
}
