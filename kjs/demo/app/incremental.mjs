import assert from "node:assert/strict"
import {cpSync, mkdtempSync, readFileSync, rmSync, symlinkSync, writeFileSync} from "node:fs"
import {join} from "node:path"
import {tmpdir} from "node:os"
import {pathToFileURL} from "node:url"
import {isRef} from "vue"
import {developmentSession} from "@evil-kt/kjs"

const root=mkdtempSync(join(tmpdir(),"kvue-incremental-"))
const base=import.meta.dirname
const file=name=>join(root,name)
const read=name=>readFileSync(file(name),"utf8")
let session
try {
  for (const path of ["package.json","kotlin.json","src"]) cpSync(join(base,path),file(path),{recursive:true})
  symlinkSync(join(base,"node_modules"),file("node_modules"),"junction")
  session=developmentSession(root)
  const first=await session.build()
  assert.ok(first.graph)
  const component="src/components/ShelfGrid.vue"
  const template=read(component)
  const stamp=read(".kjs/dev/key")
  writeFileSync(file(component),template.replace('class="grid"','class="rows"'))
  assert.equal((await session.build()).changed,false)
  writeFileSync(file(component),template.replace("current: R","current: boolean"))
  await assert.rejects(session.build(),/title/)
  assert.equal(read(".kjs/dev/key"),stamp)
  writeFileSync(file(component),template)
  await session.build()
  writeFileSync(file("src/App.kt"),read("src/App.kt").replace("latest = it.title","latest = it.title.uppercase()"))
  const next=await session.build()
  assert.equal(next.stats.fir,"resident")
  assert.equal(next.stats.backend,"resident")
  const refSource = "src/shared/RefProbe.kt"
  // Change a delegated update inside the function. Editing the class
  // initializer would change its layout contract and force a full rebuild.
  writeFileSync(file(refSource),read(refSource).replace("member.member++","member.member += 11")
    .replace("member.member == 4","member.member == 14"))
  const update = await session.build()
  assert.equal(update.stats.backend,"resident")
  const module = file(".kjs/dev/kotlin_shelf/dual/RefProbe.export.mjs")
  const probe = (await import(pathToFileURL(module))).refProbe()
  assert.equal(probe.member,14)
  assert.equal(isRef(probe.handle),true)
  assert.equal(probe.handle,probe.raw)
  probe.write(6)
  assert.equal(probe.handle.value,6)
  probe.stop()
  console.log("Resident IR retained native ref identity and delegates after a source edit")
  console.log("Template reuse, slot contract invalidation, recovery and resident Kotlin edit OK")
} finally {
  await session?.close()
  rmSync(root,{recursive:true,force:true})
}
