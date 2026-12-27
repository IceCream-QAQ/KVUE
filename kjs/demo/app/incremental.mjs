import assert from "node:assert/strict"
import {cpSync, mkdtempSync, readFileSync, rmSync, symlinkSync, writeFileSync} from "node:fs"
import {join} from "node:path"
import {tmpdir} from "node:os"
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
  console.log("Template reuse, slot contract invalidation, recovery and resident Kotlin edit OK")
} finally {
  await session?.close()
  rmSync(root,{recursive:true,force:true})
}
