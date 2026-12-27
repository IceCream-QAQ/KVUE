package dual

import com.IceCreamQAQ.KVUE.kvui.button
import com.IceCreamQAQ.KVUE.kvui.text
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode

data class Book(val title: String, val pages: Int)
data class Author(val penName: String)

fun RenderGroup.books(data: Array<Book>, receive: (String) -> Unit): ElementNode =
    RowPicker(rows = data, onSelected = { receive(it.title) }) {
        slots.item {
            val current: Book = row
            val number: Int = index
            button(current.title + ":" + number, onClick = { select() }).property("data-pick", number)
        }
    }

fun RenderGroup.authors(): ElementNode =
    RowPicker(rows = arrayOf(Author("Ada")), onSelected = { check(it.penName == "Ada") }) {
        slots.item { text(row.penName) }
    }

fun verifyTypes() {
    var label = ""
    val group = RenderGroup()
    val node = group.books(arrayOf(Book("KVUE", 7))) { label = it }.buildVNode().asDynamic()
    check(node.type === group.authors().buildVNode().asDynamic().type)
    node.props.onSelected(node.props.rows[0])
    check(label == "KVUE")
    val handle = RowPickerVue.ref<Book>()
    val first: String? = handle.value?.first()?.title
    check(first == null)
}
