package widgets

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.kvui.span
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import npm.`sample-controls`.Action as Button
import npm.`sample-controls`.default as DefaultButton
import npm.`sample-controls`.TextBox
import npm.`sample-controls`.Toggle
import npm.`sample-controls`.Field
import com.IceCreamQAQ.KVUE.vdom.knode.css
import `components/ShelfGrid.vue`.default as LocalGrid
import `components/ShelfGrid.vue`.ShelfGridVue
import com.IceCreamQAQ.KVUE.kvui.button
import npm.`sample-controls`.Grid as Table
import npm.`sample-controls`.GridVue
import com.IceCreamQAQ.KVUE.vdom.SlotContent
import npm.`sample-controls`.Choice
import npm.`sample-controls`.Defaults
import dev.kjs.jsObject
import npm.`sample-controls`.upper
import npm.`sample-controls`.CamelFirst
import npm.`sample-controls`.DashFirst

private fun <T> keep(value: T) = value

@VueComponent
class Widgets : Component() {
    @Prop(required = true) private val form by property<FormState>()
    private val books = arrayListOf(Book("Vue"), Book("Kotlin"))
    private val authors = arrayOf(Author("Ada"))
    private val options = arrayOf(jsObject("value" to "Vue","label" to "Select"))
    private var choice by ref("")
    private var many by ref(arrayOf<String>())
    private val empty = arrayOf(jsObject("value" to null, "label" to "Clear"))
    private var clearable by ref<String?>("old")
    private var optional by ref<String?>("saved")
    private var picked by ref("")
    private var selected by ref(books.first())
    private val handle = ShelfGridVue.ref<Book>()
    private val cell = SlotContent<GridVue.SlotScopes.cell<Book>> { span(row.title + index.toInt()) }
    private var visible by ref(false)
    private var enabled by ref(true)
    override val body = RenderFun {
        val action = keep(Button)
        val click: (String) -> Unit = { form.count++; form.text = it }
        action(label = upper(form.text), key = "primary", onClick = click) {
            span("Clicks: ")
            span(form.count.toString())
        }.slot("extra", RenderFun { span("extra") }).css { +"primary" }
            .onClick(click).onClick { check(form.text == it) }.ref(button)
        Button(label = "compat", slotDefault = { RenderFun { span("ible") } })
        keep(DefaultButton)(label = "from") { span(" default") }.css { +"default-action" }
        Field(vModel = form.text,
            onExpose = { if (it == null) released = true else { released = false; it.focus() } })
        TextBox(vModel = form.text)
        Toggle(bindModelValue = enabled, bindVisible = visible)
        val table = keep(Table)
        table(data = books, rowKey = "title",
            onSelect = { check(it === books.first { b -> b.title == it.title }) }) {
            slots.cell(cell)
        }.onSelect { picked = it.title }.ref(grid)
        table(data = authors, rowKey = "penName",
            onSelect = { picked = it.penName },
            slotCell = { cell -> RenderFun { span(cell.row.penName) } })
            .onSelect { check(it.penName == picked) }
        span(picked, id = "picked")
        val local = keep(LocalGrid)
        local(rows = books, key = "local", vModel = selected) {
            slots.item {
                val previousTitle = previous?.title ?: "-"
                button(row.title + "/" + info.current.title + "/" + previousTitle, onClick = { select() })
            }
            slots.footer { span("local:" + count.toInt()) }
        }.onSelect { picked = it.title }.ref(handle)
        span(selected.title, id = "selected")
        button("first", id = "first-local", onClick = { picked = handle.value!!.first().title })
        local(rows = authors, modelValue = authors.first(),
            slotItem = { author -> RenderFun { span(author.row.penName) } })
        Choice(options = options, multiple = false, modelValue = choice, onUpdateModelValue = { choice = it })
        Choice(options = options, multiple = true, modelValue = many, onUpdateModelValue = { many = it })
        Choice(options = empty, multiple = false, modelValue = clearable, onUpdateModelValue = { clearable = it })
        span(choice + "/" + many.joinToString() + "/" + (clearable ?: "empty"), id = "choices")
        val style = "outline"
        var calls = 0
        fun next(): String { calls++; return "" }
        val stored = provided("outline")
        Defaults(id = "stored", variant = keep(stored))
        Defaults(id = "skip", variant = OptionalProp.Omitted)
        Defaults(id = "omitted")
        Defaults(id = "undefined", variant = kotlin.js.undefined)
        Defaults(id = "null", variant = null)
        Defaults(id = "supplied", variant = style, enabled = false, amount = 0, text = next(),
            bindModelValue = optional)
        check(calls == 1)
        CamelFirst(ariaLabel = "first", ariaLabelProp = 2, contentProp = "a",
            contentPropProp = 42, slotDefaultProp = "x", onClickProp = 5)
        DashFirst(ariaLabel = "second", ariaLabelProp = 3)
    }
}
