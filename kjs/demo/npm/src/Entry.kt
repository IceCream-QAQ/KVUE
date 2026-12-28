package widgets

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.ref
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import npm.`sample-controls`.Action

import npm.`sample-controls`.ActionVue

internal val button = ActionVue.ref()
fun hasButton() = button.value != null
fun definition(): dynamic = ActionVue.definition.vue

internal var released = false

class FormState {
    var text by ref("demo")
    var count by ref(0)
}

@VueComponent
class Screen : Component() {
    private val form = FormState()
    override val body = RenderFun { Widgets(form = form) }
}

fun screen(): dynamic = ScreenVue.definition.vue
fun original(): dynamic = Action
fun unmounted() = released
