package dual

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.SlotNames
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.kvui.span
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
@SlotNames("default", "actions", "footer")
class ProbePanel : Component() {
    override val body = RenderFun {
        slot()
        slot("actions", fallback = RenderFun { span("Fallback", id = "fallback") })
        slot("footer")
    }
}
