import assert from "node:assert/strict"
import {writeFileSync,unlinkSync} from "node:fs"
import {spawnSync} from "node:child_process"

const path="src/Reject.kt"
const cases=`package widgets
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import npm.\`sample-controls\`.CamelFirst
import \`components/ShelfGrid.vue\`.default as LocalGrid
import \`components/ShelfGrid.vue\`.ShelfGridVue
import npm.\`sample-controls\`.CamelFirstVue
import npm.\`sample-controls\`.Grid
import npm.\`sample-controls\`.GridVue
import npm.\`sample-controls\`.Choice
import npm.\`sample-controls\`.Defaults
import dev.kjs.jsObject
import npm.\`sample-controls\`.Action
import npm.\`sample-controls\`.Field
private class Locked {
    var value=""
        private set
}
private fun RenderGroup.invalidModel(lock:Locked) {
    var writable="a"
    val frozen="b"
    Field()
    Field(vModel=frozen)
    Field(bindModelValue=lock.value)
    Field(vModel=writable,bindModelValue=writable)
    Field(vModel=writable,modelValue=writable)
    Field(vModel=writable,onUpdateModelValue={})
}
fun RenderGroup.invalid() {
    CamelFirstVue.ref().value?.internal()
    CamelFirst(ariaLabel = 1, ariaLabelProp = "bad")
    CamelFirst(ariaLabel = "a", ariaLabelProp = 1, onClick = 1)
    CamelFirst(ariaLabel = "a", ariaLabelProp = 1, content = "bad")
    CamelFirst(ariaLabel = "a", ariaLabelProp = 1, slotDefault = "bad")
    CamelFirst(ariaLabel = "a", ariaLabelProp = 1, ref = "bad")
    CamelFirst(ariaLabel = "a", ariaLabelProp = 1, key = "a", key = "b")
    Action()
    Defaults()
    Defaults(id = "bad", variant = "missing")
    Defaults(id = "bad", onUpdateModelValue = { n: Int -> println(n) })
    Action(label = false)
    Action(label = "label", disabled = 1)
    Field(modelValue = "value", onUpdateModelValue = { it.missing })
    Field(modelValue = "value", onExpose = { it?.missing() })
}
fun outside() { Action(label = "outside") }
fun RenderGroup.invalidRow(books: Array<Book>, authors: Array<Author>) {
    Grid(data = books, rowKey = "title", slotCell = { RenderFun {} }).onSelect { it.penName }
    Grid(data = authors, rowKey = "penName", slotCell = { RenderFun {} }).onSelect { it.title }
    Grid(data = books, rowKey = "title", slotCell = { RenderFun {} }).ref(GridVue.ref<Author>())
    GridVue.ref<Book>().value?.first()?.penName
    GridVue.ref<Book>().value?.active = Author("Ada")
    GridVue.ref<Book>().value?.size = 2.0
    GridVue.ref<Book>().value?.missing()
    LocalGrid(rows = books, modelValue = books[0])
    LocalGrid(rows = books, vModel = books.first()) { slots.item {} }
    LocalGrid(rows = books, modelValue = books[0]) { slots.item { info.current.penName } }
    LocalGrid(rows = books, modelValue = books[0]) { slots.item {} }.onSelect { it.penName }
    LocalGrid(rows = books, modelValue = books[0]) { slots.item {} }.ref(ShelfGridVue.ref<Author>())
    Grid(data = books, rowKey = "title")
    Grid(data = books, rowKey = "title") { slots.cell { row.penName } }
    Grid(data = authors, rowKey = "penName") { slots.cell { row.title } }
    Grid(data = books, rowKey = "title") { slots.unknown {} }
    Grid(data = books, rowKey = "title") { if (books.isNotEmpty()) slots.cell {} }
    Grid(data = books, rowKey = "title") { slots.cell {}; slots.cell {} }
    Grid(data = books, rowKey = "title", slotCell = { RenderFun {} }) { slots.cell {} }
    Grid(data = books, rowKey = "title") { Grid(data = books, rowKey = "title") { slots.cell {} } }
    Action(label = "bad", slotDefault = { RenderFun {} }) { println("duplicate") }
    Grid(data = books, rowKey = "penName", slotCell = { RenderFun {} })
    Grid(data = books, rowKey = "title", slotCell = { c -> RenderFun { c.row.penName } })
    Grid(data = authors, rowKey = "penName", onSelect = { it.title }, slotCell = { RenderFun {} })
    Grid(data = authors, rowKey = "penName", slotCell = { c -> RenderFun { c.value.title } })
    val options = arrayOf(jsObject("label" to "Entry", "value" to "abc"))
    Choice(options = options, multiple = true, modelValue = "abc")
    Choice(options = options, multiple = false, modelValue = 5)
    Choice(options = options, multiple = false, modelValue = "abc", onUpdateModelValue = { n: Int -> println(n) })
    Choice(options = options, multiple = false, modelValue = null)
}
`
writeFileSync(path,cases,{flag:"wx"})
try {
  const result=spawnSync(process.execPath,["node_modules/@evil-kt/kjs/bin/kjs.mjs","check"],{encoding:"utf8"})
  const diagnostics=result.stdout+"\n"+result.stderr
  assert.notEqual(result.status,0)
  for (const [i,line] of cases.split("\n").entries()) {
    if (/^    (?:\w+\(|GridVue\.|CamelFirstVue\.)|^fun outside/.test(line)) assert.ok(diagnostics.includes("Reject.kt:"+(i+1)+":"),diagnostics)
  }
  console.log("PASS missing props, wrong types, callbacks, instance and render context")
} finally { unlinkSync(path) }

// An older generated declaration can still address the same export. Test
// that contract separately so the application needs no generated interfaces.
const legacy=`package legacy
import com.IceCreamQAQ.KVUE.annotation.JsComponent
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.provided
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
@JsComponent(module = "sample-controls", exportName = "Defaults", hasInstance = true)
interface OldDefaults {
    @Prop(required = true) val id: String
    @Prop(required = false) val variant: String?
}
fun RenderGroup.legacy() {
    OldDefaults(id = "omitted")
    OldDefaults(id = "clear", variant = provided(null))
    OldDefaults(id = "set", variant = provided("outline"))
}`
writeFileSync(path,legacy,{flag:"wx"})
try {
  const check=spawnSync(process.execPath,["node_modules/@evil-kt/kjs/bin/kjs.mjs","check"],{encoding:"utf8"})
  assert.equal(check.status,0,check.stdout+"\n"+check.stderr)
  console.log("PASS legacy provided and omission")
} finally { unlinkSync(path) }
