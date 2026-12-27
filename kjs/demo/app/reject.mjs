import assert from "node:assert/strict"
import {spawnSync} from "node:child_process"
import {cpSync, mkdtempSync, readFileSync, rmSync, symlinkSync, writeFileSync} from "node:fs"
import {join} from "node:path"
import {tmpdir} from "node:os"

// Invalid programs live outside the application so they never affect Vite or IDEA.
const root = mkdtempSync(join(tmpdir(),"kvue-negative-"))
const source = import.meta.dirname
try {
  for (const name of ["src","kotlin.json","package.json"]) cpSync(join(source,name),join(root,name),{recursive:true})
  symlinkSync(join(source,"node_modules"),join(root,"node_modules"),"junction")
  const file=join(root,"src/App.kt")
  const rows=join(root,"src/shared/Rows.kt")
  const entry=join(root,"src/Entry.kt")
  const refs=join(root,"src/shared/RefProbe.kt")
  const refSource=readFileSync(refs,"utf8")
  const sourceEntry=readFileSync(entry,"utf8")
  const original=readFileSync(file,"utf8")
  const shared=readFileSync(rows,"utf8")
  function check(app,kt,patterns) {
    writeFileSync(file,app)
    writeFileSync(rows,kt)
    const result=spawnSync(process.execPath,[join(source,"node_modules/@evil-kt/kjs/bin/kjs.mjs"),"check","--force"],
      {cwd:root,encoding:"utf8"})
    if (result.error) throw result.error
    const output=result.stdout+result.stderr
    console.log(output.split("\n").filter(s=>s.includes("error:")).join("\n"))
    assert.notEqual(result.status,0)
    for (const pattern of patterns) assert.match(output,pattern)
  }
  const matrix=join(root,"src/TableMatrix.kt")
  writeFileSync(matrix,readFileSync(matrix,"utf8")
    .replace('selected("kt", it.isbn)','it.id = 7')
    .replace("c.row.objectOnly","c.row.scriptOnly")
    .replace('selected("js", it.isbn)','selected("js", it.objectOnly)'))
  writeFileSync(join(root,"src/InvalidKeys.kt"),`package dual
import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.\`fun\`.jso
fun badKeys() {
    val state = reactive(jso("title" to "A", "pages" to 5))
    nativeRefs(state).absent.value
    nativeRefs(state).pages.value = "no"
    nativeReadonlyRefs(state).title.value = "no"
    nativeRef(state, "missing")
}
fun badRaw(): Int = toRaw(reactive(RowState(ref(5)))).count
fun badShallow(): Int {
    val source = shallowReactive(jso("pages" to ref(5)))
    nativeRefs(source).pages.value.value
    return nativeRef(source, "pages").value.value
}
fun replaceLocked() {
    val source = reactive(jso("pages" to 1))
    val fields = nativeReadonlyRefs(source)
    fields.pages = fields.pages
}
`)
  writeFileSync(join(root,"src/InvalidRef.kt"),`package dual
import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.reactive.RefValue
fun twice(): Int = ref(ref(1)).value.value
fun extra(): RefValue<Int> = existing().value
fun badDeep() = reactive(RowState(ref(1))).count.value
fun readOnly() { readonly(RowState(ref(1))).count = 123 }
fun staleWrite() { reactive(RowState(ref(1))).count = "bad" }
`)
  writeFileSync(refs,refSource.replace("var count by stored.element",`var count by stored.element
    val wrong: String = retain(stored.element).value
    count = "wrong"`))
  writeFileSync(join(root,"src/RejectPicker.kt"),readFileSync(join(source,"RejectPicker.kt.txt")))
  writeFileSync(entry,sourceEntry.replace("refs.title.value","refs.title.value.nonexistent"))
  check(original.replace("scope.info.current.title","scope.info.current.penName")
      .replace("author.row.penName","author.row.pages")
      .replace("cell.row.isbn","cell.row.price")
      .replace("latest = it.isbn","latest = it.eventUnknown")
      .replace('rowKey = "id", field = "isbn"','rowKey = "unknownKey", field = "unknownColumn"'),
    shared.replace("current.title","current.noBookField")
      .replace("text(row.penName)","text(row.noAuthorField)")
      .replace("handle.value?.first()?.title","handle.value?.first()?.missingExposed"),
    ["penName","pages","price","eventUnknown","nonexistent","noBookField","noAuthorField","missingExposed"]
      .map(name=>new RegExp("unresolved reference '"+name+"'","i"))
      .concat([/TS2322.*unknownKey/,/TS2322.*unknownColumn/,
        /TableMatrix\.kt:.*(?:reassigned|immutable|readonly)/i,
        /TableMatrix\.kt:.*unresolved reference 'scriptOnly'/i,
        /TableMatrix\.kt:.*unresolved reference 'objectOnly'/i,
        /InvalidKeys\.kt:6:.*unresolved reference 'absent'/i,
        /InvalidKeys\.kt:7:.*(?:mismatch|TS2322)/i,
        /InvalidKeys\.kt:8:.*(?:readonly|reassigned|immutable)/i,
        /InvalidKeys\.kt:9:.*(?:TS23|TS27|keyof)/i,
        /InvalidKeys\.kt:11:.*mismatch.*Int/i,
        /InvalidKeys\.kt:14:.*unresolved reference 'value'/i,
        /InvalidKeys\.kt:15:.*unresolved reference 'value'/i,
        /InvalidKeys\.kt:20:.*(?:readonly|reassigned|immutable)/i,
        /RejectPicker\.kt:8:\d+.*(?:reassigned|read-only|immutable)/i,
        /RejectPicker\.kt:9:\d+.*unknownSlot/i,
        /RejectPicker\.kt:12:\d+.*missingField/i,
        /InvalidRef\.kt:4:.*unresolved reference 'value'/i,
        /InvalidRef\.kt:5:.*mismatch.*Int/i,
        /InvalidRef\.kt:6:.*unresolved reference 'value'/i,
        /InvalidRef\.kt:7:.*(?:readonly|reassigned|immutable)/i,
        /InvalidRef\.kt:8:.*(?:mismatch|TS2322)/i,
        /RejectPicker\.kt:4:\d+.*(?:parameter|argument).*rows/i,
        /RejectPicker\.kt:6:\d+.*(?:mismatch|expected)/i,
        /RefProbe\.kt:.*initializer type mismatch.*String.*Int/i,
        /RefProbe\.kt:.*assignment type mismatch.*String.*Int/i]))
  writeFileSync(refs,refSource)
  writeFileSync(entry,sourceEntry)
  check(original.replace("RecordTable(data = table.value", 'RecordTable(data = arrayOf(Author("x"))')
      .replace("onUpdateModelValue = { picked = it }","onUpdateModelValue = { picked = it.badModel }"),
    shared,[/TS2344.*id/,/unresolved reference 'badModel'/i])
  console.log("Invalid generic ref values, delegate writes, field names, model payloads, events, slots and exposed methods rejected")
} finally { rmSync(root,{recursive:true,force:true}) }
