import test from "node:test"
import assert from "node:assert/strict"
import {checkSource,checkArchive,published} from "./release.mjs"
import {mkdtempSync,writeFileSync,mkdirSync,readFileSync,rmSync} from "node:fs"
import {execFileSync} from "node:child_process"
import {tmpdir} from "node:os"
import {join} from "node:path"
import {createHash} from "node:crypto"

const tag="v0.0.3", sha="a".repeat(40)
test("only a verified tag with matching commit and Central publication is eligible",()=>{
  const run={repository:{full_name:"IceCream-QAQ/KVUE"},path:".github/workflows/ci.yml",
    event:"push",head_branch:tag,head_sha:sha,conclusion:"success"}
  const jobs={jobs:["签名并发布到 Maven Central","独立 KMP 与 kjs 双栈验收"].map(name=>({name,conclusion:"success"}))}
  checkSource(run,jobs,tag,sha)
  for(const bad of [{path:"other.yml"},{head_sha:"b".repeat(40)},{head_branch:"master"},{event:"pull_request"},{conclusion:"failure"}])
    assert.throws(()=>checkSource({...run,...bad},jobs,tag,sha))
  assert.throws(()=>checkSource(run,{jobs:[]},tag,sha))
  assert.throws(()=>checkSource(run,jobs,"v0.0.3-SNAPSHOT",sha))
})

test("validate packed bytes and skip only an identical published version",async t=>{
  const dir=mkdtempSync(join(tmpdir(),"kvue-promotion-"))
  t.after(()=>rmSync(dir,{recursive:true,force:true}))
  const filename="icecreamqaq-kvue-0.0.3.tgz"
  const path=join(dir,filename)
  mkdirSync(join(dir,"package"))
  const pkg={name:"@icecreamqaq/kvue",version:"0.0.3",publishConfig:{access:"public"},
    peerDependencies:{vue:"^3","@evil-kt/kjs":">=0.0.7"}}
  writeFileSync(join(dir,"package/package.json"),JSON.stringify(pkg))
  execFileSync("tar",["-czf",filename,"package"],{cwd:dir})
  writeFileSync(path+".sha256",createHash("sha256").update(readFileSync(path)).digest("hex")+"  "+filename)
  const artifact=checkArchive(dir,tag)
  assert.equal(await published(artifact,async()=>({status:404})),false)
  const lookup=integrity=>async()=>({status:200,json:async()=>({...pkg,dist:{integrity}})})
  assert.equal(await published(artifact,lookup(artifact.integrity)),true)
  await assert.rejects(published(artifact,lookup("different")),/different bytes/)
  await assert.rejects(published(artifact,async()=>({status:503})),/publication state/)
  writeFileSync(path,"tampered")
  assert.throws(()=>checkArchive(dir,tag))
})
