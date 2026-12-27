package dual

import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.kvui.button
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.buildVNodes

private external interface PickerRow { val title: String }

@OptIn(kotlin.js.ExperimentalJsExport::class)
@JsExport
fun pickerProbe(title: String, selectTitle: (String) -> Unit): dynamic {
    val item = jso("title" to title).unsafeCast<PickerRow>()
    return RenderFun {
        RowPicker(rows = arrayOf(item), onSelected = { selectTitle(it.title) }) {
            slots.item {
                button(row.title + ":" + index, onClick = { select() }).property("data-probe", index)
            }
        }
    }.buildVNodes()[0]
}
