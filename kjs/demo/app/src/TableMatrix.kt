package dual

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.reactive.RefValue
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import `components/RecordTable.vue`.default as RecordTable
import local.scriptRows.scriptRow

data class StockItem(val id: Int, var isbn: String)
private fun objectRow(id: Int, isbn: String) = jso("id" to id, "isbn" to isbn, "objectOnly" to true)

// The same operations run on each real list. The raw case deliberately
// bypasses Vue, including the row proxy, independently of representation.
private fun <T> change(action: String, rows: RefValue<ArrayList<T>>,
                       create: (Int, String) -> T, edit: (T, String) -> Unit) {
    when (action) {
        "raw" -> edit(toRaw(rows.value[0]), "hidden")
        "edit" -> edit(rows.value[0], "edited")
        "append" -> rows.value.add(create(2, "added"))
        "replace" -> rows.value[0] = create(1, "replaced")
        "clear" -> rows.value.clear()
        "reset" -> rows.value = arrayListOf(create(9, "reset"))
    }
}

@VueComponent
class TableMatrix : Component() {
    private val kotlinRows = ref(arrayListOf(StockItem(1, "start")))
    private val objects = ref(arrayListOf(objectRow(1, "start")))
    private val scripts = ref(arrayListOf(scriptRow(1.0, "start")))
    private var picked by ref("")
    private var events by ref(0)

    private fun selected(source: String, value: String) {
        events++
        picked = source + ":" + value
    }
    private fun mutate(action: String) {
        change(action, kotlinRows, ::StockItem) { row, text -> row.isbn = text }
        change(action, objects, ::objectRow) { row, text -> row.isbn = text }
        change(action, scripts, { id,text -> scriptRow(id.toDouble(), text) }) { row, text -> row.isbn = text }
    }
    override val body = RenderFun {
        p(picked + ":" + events, id = "selection")
        for (key in arrayOf("raw","edit","append","replace","clear","reset"))
            button(key, onClick = { mutate(key) }).property("data-action", key)
        RecordTable(data = kotlinRows.value, rowKey = "id", field = "isbn",
            onSelected = { selected("kt", it.isbn) },
            slotCell = { c -> RenderFun {
                button(c.row.isbn, onClick = { c.select() }).property("data-kt", c.index)
            } })
        RecordTable(data = objects.value, rowKey = "id", field = "isbn",
            onSelected = { selected("obj", it.isbn) },
            slotCell = { c -> RenderFun {
                check(c.row.objectOnly)
                button(c.row.isbn, onClick = { c.select() }).property("data-obj", c.index)
            } })
        RecordTable(data = scripts.value, rowKey = "id", field = "isbn",
            onSelected = { selected("js", it.isbn) },
            slotCell = { c -> RenderFun {
                check(c.row.scriptOnly)
                button(c.row.isbn, onClick = { c.select() }).property("data-js", c.index)
            } })
    }
}

@OptIn(kotlin.js.ExperimentalJsExport::class)
@JsExport
fun matrix() = TableMatrixVue.definition.vue
