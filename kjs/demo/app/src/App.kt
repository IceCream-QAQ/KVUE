package dual

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import `components/ShelfGrid.vue`.default as ShelfGrid
import `components/RecordTable.vue`.default as RecordTable

private fun <T> keep(input: T) = input

@VueComponent
class Shelf : Component() {
    private val items = arrayOf(Book("Kotlin", 12), Book("Vue", 28))
    private val authors = arrayOf(Author("Ada"))
    private val table = ref(arrayListOf(jso("id" to 1, "isbn" to "K-001")))
    private var picked by ref(items.first())
    private var latest by ref("ready")
    private val count by computed { picked.pages + 1 }
    override val body = RenderFun {
        val grid = keep(ShelfGrid)
        h1("Books")
        p(picked.title + ":" + count + ":" + latest, id = "state")
        books(items) { latest = it }
        authors()
        grid(rows = items, modelValue = picked,
            onUpdateModelValue = { picked = it },
            onSelect = { latest = it.title },
            slotItem = { scope -> RenderFun {
                val row: Book = scope.row
                val current = scope.info.current.title
                val previous = scope.previous?.title ?: "first"
                button(current + "/" + row.pages + "/" + previous, onClick = { scope.select() })
                    .property("data-row", scope.index)
            } },
            slotFooter = { meta -> RenderFun { span("count:" + meta.count.toInt()) } })
        RecordTable(data = table.value, rowKey = "id", field = "isbn",
            onSelected = { latest = it.isbn },
            slotCell = { cell -> RenderFun {
                button(cell.row.isbn, onClick = { cell.select() }).property("data-cell", cell.index)
            } })
        button("append", id = "append", onClick = {
            table.value.add(jso("id" to 2, "isbn" to "K-002"))
        })
        grid(rows = authors, modelValue = authors[0],
            onSelect = { latest = it.penName },
            slotItem = { author -> RenderFun { button(author.row.penName, onClick = { author.select() }) } })
    }
}
