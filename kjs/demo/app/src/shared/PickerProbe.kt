package dual

import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.kvui.button
import com.IceCreamQAQ.KVUE.kvui.span
import com.IceCreamQAQ.KVUE.vdom.SlotContent
import com.IceCreamQAQ.KVUE.vdom.renderSlot
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.buildVNodes

private external interface PickerRow { val title: String }

@OptIn(kotlin.js.ExperimentalJsExport::class)
@JsExport
fun pickerProbe(title: String, selectTitle: (String) -> Unit): dynamic {
    val item = jso("title" to title).unsafeCast<PickerRow>()
    val rowContent = SlotContent<RowPickerVue.SlotScopes.item<PickerRow>> {
        button(row.title + ":" + index, onClick = { select() }).property("data-probe", index)
    }
    return RenderFun {
        RowPicker(rows = arrayOf(item), onSelected = { selectTitle(it.title) }) {
            slots.item { renderSlot(rowContent) }
        }
    }.buildVNodes()[0]
}

@OptIn(kotlin.js.ExperimentalJsExport::class)
@JsExport
fun panelProbe(title: String, mode: Int, mark: (String) -> Unit): dynamic {
    val form = RenderFun { mark("form"); span(title, id = "form") }
    val footer = RenderFun { mark("footer"); span("End", id = "end") }
    val actions: RenderFun? = when (mode) {
        0 -> null
        1 -> RenderFun { mark("empty") }
        else -> RenderFun { mark("actions"); button("Save", id = "save") }
    }
    return RenderFun {
        ProbePanel {
            slots.actions(actions)
            slots.footer(footer)
            render(form)
            render(null)
        }
    }.buildVNodes()[0]
}
