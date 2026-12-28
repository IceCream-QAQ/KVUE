package dual

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent(exportName = "RowPickerComponent")
class RowPicker<T : Any> : Component() {
    @Prop(required = true) private val rows: Array<T> by property()
    @Emit private val selected: (T) -> Unit by event()

    @Slot("item")
    interface Item<T> {
        val row: T
        val index: Int
        @SlotProp("choose") val select: () -> Unit
    }

    @Expose fun first(): T = rows.first()

    override val body = RenderFun {
        rows.forEachIndexed { i, item ->
            val select = { selected(item) }
            slot("item", mapOf("row" to item, "index" to i, "choose" to select))
        }
    }
}
