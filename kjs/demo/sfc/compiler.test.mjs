import assert from "node:assert/strict"
import {mkdtempSync, mkdirSync, readdirSync, readFileSync, rmSync, statSync, unlinkSync, writeFileSync} from "node:fs"
import {tmpdir} from "node:os"
import {join} from "node:path"
import test from "node:test"
import {kvueSfc, prepareKotlinSfc} from "@icecreamqaq/kvue/vite"

function fixture(t) {
  const root = mkdtempSync(join(tmpdir(),"kvue-compile-"))
  t.after(()=>rmSync(root,{recursive:true,force:true}))
  const src = join(root,"src")
  const output = join(src,".kvue-sfc")
  mkdirSync(src)
  return { root, src, output, generated:()=>readdirSync(output).filter(f=>f.endsWith(".kt")).map(f=>join(output,f)) }
}

test("same basename, entity decoding, imports, nested for scopes and Vue passthrough", t=>{
  const {root,src,generated} = fixture(t)
  const file = join(src,"Example.vue")
  const raw = `<template>
    <div v-for="row in rows"><b v-for="cell in row" v-show="cell &lt; 3">{{ cell }}</b></div>
  </template>
  <script setup lang='kjs'>
  /* import fake /* nested */ */
  import demo.values as rows; val message = """hello
  import inside.a.string"""
  </script><style scoped>b { color: red }</style>`
  writeFileSync(file,raw)
  mkdirSync(join(src,"child"))
  writeFileSync(join(src,"child/Example.vue"),raw)
  const plain = join(src,"Plain.vue")
  writeFileSync(plain,'<script setup lang="ts">const kjs = 0</script>')
  const plugin = kvueSfc()
  plugin.configResolved({root})
  const code = plugin.transform(raw,file).code
  assert.equal(plugin.transform("",plain),undefined)
  assert.equal(plugin.transform("",file+"?vue&type=style"),undefined)
  assert.ok(code.includes("<style scoped>b { color: red }</style>"))
  assert.ok(!code.includes("cell &lt;"))
  assert.equal(generated().length,2)
  const kt = readFileSync(generated()[0],"utf8")
  assert.ok(kt.includes("cell < 3"))
  assert.ok(kt.indexOf("import demo.values") < kt.indexOf("fun KvueSfc"))
  assert.ok(kt.indexOf("val message") > kt.indexOf("fun KvueSfc"))
  assert.ok(kt.indexOf("import inside") > kt.indexOf("fun KvueSfc"))
  assert.ok(generated().every(file=>file.endsWith("_Example.kt")))
  assert.equal(kt.match(/mapIndexed/g).length,2)
  const stamps = generated().map(f=>statSync(f).mtimeMs)
  writeFileSync(file,raw.replace("red","blue"))
  prepareKotlinSfc({root})
  assert.deepEqual(generated().map(f=>statSync(f).mtimeMs),stamps)
  unlinkSync(file)
  prepareKotlinSfc({root})
  assert.equal(generated().length,1)
})

test("unsupported SFC forms identify the original component", t=>{
  const {root,src} = fixture(t)
  const script = '<script setup lang="kotlin">val x = 1</script>'
  for (const [source,reason] of [
    [script+'<script lang="ts">export default {}</script><template/>',/single Kotlin/],
    [script+'<template><X #default="{ row }"/></template>',/Scoped slots/],
    [script+'<template><p v-for="(x,y,z) in xs"/></template>',/Expected v-for/],
    [script+'<template><p :[name]="x"/></template>',/Dynamic directive/],
    [script+'<template expressions="ts">{{ x }}</template>',/Expected expressions/],
    ['<script lang="kjs" src="foo.kt"/><template>test</template>',/inline Kotlin/]
  ]) {
    writeFileSync(join(src,"Broken.vue"),source)
    assert.throws(()=>prepareKotlinSfc({root}),error=>{
      assert.match(error.message,/src\/Broken\.vue:\d+:\d+/)
      assert.match(error.message,reason)
      return true
    })
  }
})

test("never overwrite or delete an unowned file", t=>{
  const {root,src,generated} = fixture(t)
  const file = join(src,"Example.vue")
  writeFileSync(file,'<script setup lang="kotlin">val x = 1</script><template>{{ x }}</template>')
  prepareKotlinSfc({root})
  const [target] = generated()
  writeFileSync(target,"// handwritten")
  assert.throws(()=>prepareKotlinSfc({root}),/non-generated/)
  unlinkSync(file)
  assert.throws(()=>prepareKotlinSfc({root}),/non-generated/)
  assert.equal(readFileSync(target,"utf8"),"// handwritten")
})
