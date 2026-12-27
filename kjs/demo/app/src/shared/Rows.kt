package dual

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.`fun`.jso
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

private fun propertyRefs() {
    val source = ref(4)
    check(toRef(source) === source)
    val derived by toRef { source.value * 2 }
    check(derived == 8)

    val state = reactive(jso("title" to "draft", "pages" to 1))
    val indexed = toRefs(state)
    val native = nativeRefs(state)
    var page by toRef<Int>(state,"pages")
    page = 2
    check(native.pages.value == 2 && indexed.getValue("pages").value == 2)
    native.pages.value = 3
    check(page == 3)
    val fallback = toRef(state,"missing",17)
    check(fallback.value == 17)
    fallback.value = 19
    val updated: Any = state
    check(updated.asDynamic().missing == 19)
}

fun verifyTypes() {
    propertyRefs()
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
