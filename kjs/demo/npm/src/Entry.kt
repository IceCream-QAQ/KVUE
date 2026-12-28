package widgets

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.ref
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import npm.`sample-controls`.Action

import npm.`sample-controls`.ActionVue
import npm.`sample-controls`.GridVue

class Book(val title: String)
class Author(val penName: String)

internal val grid = GridVue.ref<Book>()
fun gridSummary(): String {
    val table = grid.value ?: return "unmounted"
    table.active = Book("updated")
    return table.first().title + "/" + table.active.title + "/" + table.size.toInt()
}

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
