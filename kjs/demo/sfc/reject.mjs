import assert from "node:assert/strict"
import {spawnSync} from "node:child_process"
import {cpSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, symlinkSync, writeFileSync} from "node:fs"
import {tmpdir} from "node:os"
import {join} from "node:path"
import {prepareKotlinSfc} from "@icecreamqaq/kvue/vite"

const root = mkdtempSync(join(tmpdir(),"kvue-sfc-errors-"))
const base = import.meta.dirname
try {
  for (const name of ["package.json","kotlin.json"]) cpSync(join(base,name),join(root,name))
  symlinkSync(join(base,"node_modules"),join(root,"node_modules"),"junction")
  mkdirSync(join(root,"src"))
  const file = join(root,"src/Books.vue")
  const books = readFileSync(join(base,"src/Books.vue"),"utf8")
  writeFileSync(file,books.replace("book.title.uppercase()", "book.missingTitle")
    .replace('var query by ref("")', 'val query by ref("")'))
  prepareKotlinSfc({root})
  const check = spawnSync(process.execPath,[join(base,"node_modules/@evil-kt/kjs/bin/kjs.mjs"),"check"],
    {cwd:root,encoding:"utf8"})
  if (check.error) throw check.error
  const errors = check.stdout + check.stderr
  console.log(errors.split("\n").filter(line=>line.includes("error:")).join("\n"))
  assert.notEqual(check.status,0)
  assert.match(errors,/_Books\.kt:\d+:\d+:[^\n]*missingTitle/)
  assert.match(errors,/cannot be reassigned/i)
  const generated = () => readdirSync(join(root,"src/.kvue-sfc")).filter(f=>f.endsWith(".kt"))
  assert.equal(generated().length,1)
  writeFileSync(file,'<script setup lang="ts">const name = "Vue"</script>')
  prepareKotlinSfc({root})
  assert.deepEqual(generated(),[])
  console.log("PASS Kotlin rejects unknown loop members and readonly v-model, stale output removed")
} finally {
  rmSync(root,{recursive:true,force:true})
}
