import assert from "node:assert/strict"
import {writeFileSync,unlinkSync} from "node:fs"
import {spawnSync} from "node:child_process"

const path="src/Reject.kt"
const cases=`package widgets
import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import npm.\`sample-controls\`.Action
import npm.\`sample-controls\`.Field
fun RenderGroup.invalid() {
    Action()
    Action(label = false)
    Action(label = "label", disabled = 1)
    Field(modelValue = "value", onUpdateModelValue = { it.missing })
    Field(modelValue = "value", onExpose = { it?.missing() })
}
fun outside() { Action(label = "outside") }
`
writeFileSync(path,cases,{flag:"wx"})
try {
  const result=spawnSync(process.execPath,["node_modules/@evil-kt/kjs/bin/kjs.mjs","check"],{encoding:"utf8"})
  const diagnostics=result.stdout+"\n"+result.stderr
  assert.notEqual(result.status,0)
  for (const line of [6,7,8,9,10,12]) assert.ok(diagnostics.includes("Reject.kt:"+line+":"),diagnostics)
  console.log("PASS missing props, wrong types, callbacks, instance and render context")
} finally { unlinkSync(path) }
