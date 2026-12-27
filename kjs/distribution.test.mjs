import test from "node:test"
import assert from "node:assert/strict"
import {readFileSync} from "node:fs"
import {roles,verifyDistribution} from "./distribution.mjs"

function fixture() {
  const pkg=JSON.parse(readFileSync(new URL("./package.json",import.meta.url)))
  pkg.version="0.0.3"
  const part=(artifact,path)=>({artifact,path,sha256:"a".repeat(64)})
  const parts=[
    ...Object.entries(roles).map(([name,role])=>part(
      "com.icecreamqaq.kvue:"+name+":"+pkg.version,role+"/"+name+"-"+pkg.version+(role==="klib"?".klib":".jar"))),
    ...["kotlinpoet-jvm","kotlinpoet-ksp"].map(name=>part("com.squareup:"+name+":2.4.0","ksp/"+name+"-2.4.0.jar")),
    ...pkg.kjs.plugins.map(path=>part("KVUE/"+path.slice(2),path.slice(2)))
  ]
  pkg.kjs.integrity=Object.fromEntries(parts.map(p=>[p.path,p.sha256]))
  const graph={version:pkg.version,producer:{kotlin:"2.3.21",kspApi:"2.3.12",annotations:"0.0.6"},
    consumer:{kotlin:pkg.kjs.kotlin,ksp:pkg.kjs.ksp,compilerPlugin:"kvue-compiler-plugin"},parts}
  return {pkg,graph}
}

test("KLIB producer and application KSP versions are independent",()=>{
  const {pkg,graph}=fixture()
  verifyDistribution(pkg,graph)
  assert.notEqual(graph.producer.kspApi,graph.consumer.ksp)
})

for (const [name,change,expected] of [
  ["missing KLIB",g=>g.parts.shift(),/Missing kvue-runtime-js/],
  ["missing processor dependency",g=>g.parts.splice(6,1),/Missing kotlinpoet-jvm/],
  ["duplicate artifact",g=>g.parts.push({...g.parts[0]}),/Duplicate component.*kvue-runtime-js/],
  ["bad digest",g=>g.parts[0].sha256="b".repeat(64),/Digest mismatch.*kvue-runtime-js/],
  ["old annotations",g=>g.producer.annotations="0.0.1",/kjs-annotations/],
  ["unknown KSP",g=>g.consumer.ksp="99",/consumer KSP/],
  ["unknown Kotlin",g=>g.consumer.kotlin="99",/consumer Kotlin/],
  ["other compiler plugin",g=>g.consumer.compilerPlugin="kvue-compiler-plugin-kotlin-2.3.21",/compiler plugin variant/],
  ["missing editor entry",g=>g.parts.pop(),/Missing \.\/plugins\/editor\.mjs/]
]) test("reject "+name,()=>{
  const {pkg,graph}=fixture()
  change(graph)
  assert.throws(()=>verifyDistribution(pkg,graph),expected)
})
