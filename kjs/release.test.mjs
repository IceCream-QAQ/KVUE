import test from "node:test"
import assert from "node:assert/strict"
import {checkSource,checkArchive,published,promotion} from "./release.mjs"
import {mkdtempSync,writeFileSync,mkdirSync,readFileSync,rmSync} from "node:fs"
import {execFileSync} from "node:child_process"
import {tmpdir} from "node:os"
import {join} from "node:path"
import {createHash} from "node:crypto"

const tag="v0.0.3", sha="a".repeat(40), repo="IceCream-QAQ/KVUE"
const ref="refs/tags/"+tag, runId="52428309662"
const run={id:Number(runId),repository:{full_name:repo},path:".github/workflows/ci.yml",
  event:"push",head_branch:tag,head_sha:sha,status:"completed",conclusion:"success"}
const jobs={jobs:["签名并发布到 Maven Central","独立 KMP 与 kjs 双栈验收"].map(name=>({name,conclusion:"success"}))}
const tagRun={GITHUB_REPOSITORY:repo,GITHUB_EVENT_NAME:"push",GITHUB_REF:ref,GITHUB_SHA:sha,
  GITHUB_REF_NAME:tag,GITHUB_RUN_ID:runId,CENTRAL_RESULT:"success"}
const manual={GITHUB_REPOSITORY:repo,GITHUB_EVENT_NAME:"workflow_dispatch",GITHUB_REF:"refs/heads/master",
  GITHUB_SHA:"b".repeat(40),RUN_ID:runId,TAG:tag,PUBLISH:"false"}

// Reject any unexpected lookup, including a lookup of the still-running workflow.
const lookup=(source,results)=>path=>{
  if (path==="commits/"+ref) return {sha}
  if (source && path==="actions/runs/"+runId) return source
  if (results && path==="actions/runs/"+runId+"/jobs?per_page=100") return results
  throw new Error("Unexpected lookup: "+path)
}
const expected={tag,runId,commit:sha,publish:true}

test("automatic publishing uses this stable tag and run only after Central succeeds",()=>{
  assert.deepEqual(promotion({...tagRun,TAG:"v1.0.0",RUN_ID:"1",PUBLISH:"false"},lookup()),expected)
  for(const bad of [
    {GITHUB_EVENT_NAME:"pull_request"},{GITHUB_REPOSITORY:"other/KVUE"},{GITHUB_RUN_ID:""},
    {GITHUB_REF:"refs/heads/master"},{GITHUB_REF:"refs/heads/"+tag},{GITHUB_SHA:"b".repeat(40)},
    ...["failure","skipped","cancelled",""].map(CENTRAL_RESULT=>({CENTRAL_RESULT}))
  ]) assert.throws(()=>promotion({...tagRun,...bad},lookup()))
  for(const value of ["v0.0.3-SNAPSHOT","v0.0.3-RC1","v0.00.3","v1.2","0.0.3"]) {
    const bad={...tagRun,GITHUB_REF_NAME:value,GITHUB_REF:"refs/tags/"+value}
    assert.throws(()=>promotion(bad,lookup()),/stable/)
  }
})

test("master can verify an existing run, only the same tag may retry a publication",()=>{
  const get=lookup(run,jobs)
  assert.deepEqual(promotion(manual,get),{...expected,publish:false})
  const retry={...manual,GITHUB_REF:ref,GITHUB_SHA:sha,PUBLISH:"true"}
  assert.deepEqual(promotion(retry,get),expected)
  assert.throws(()=>promotion({...manual,PUBLISH:"true"},get),/release tag/)
  assert.throws(()=>promotion({...retry,GITHUB_REF:"refs/tags/v0.0.4"},get),/release tag/)
  assert.throws(()=>promotion({...retry,GITHUB_SHA:"c".repeat(40)},get),/moved/)
  assert.throws(()=>promotion({...manual,RUN_ID:"../1"},get),/run ID/)
  assert.throws(()=>promotion({...manual,TAG:""},get),/stable/)
  for(const bad of [{id:10},{status:"in_progress"},{path:"other.yml"},{repository:{full_name:"other/KVUE"}},
    {head_sha:"b".repeat(40)},{head_branch:"master"},{event:"pull_request"},{conclusion:"failure"}])
    assert.throws(()=>promotion(retry,lookup({...run,...bad},jobs)))
  for (const job of jobs.jobs)
    assert.throws(()=>promotion(retry,lookup(run,{jobs:[job]})),/Missing successful/)
})

test("a failed run is recoverable only for an npm failure after successful dual and Central jobs",()=>{
  const failed={...run,conclusion:"failure"}
  const withFailure=name=>({jobs:[...jobs.jobs,{name,conclusion:"failure"}]})
  for(const name of ["核验 npm 标签归档","发布 npm 正式包"])
    checkSource(failed,withFailure(name),tag,sha)
  assert.throws(()=>checkSource(failed,withFailure("other"),tag,sha))
  assert.throws(()=>checkSource({...failed,conclusion:"cancelled"},withFailure("发布 npm 正式包"),tag,sha))
  assert.throws(()=>checkSource(failed,{jobs:withFailure("发布 npm 正式包").jobs.slice(1)},tag,sha))
})

test("validate packed bytes and skip only an identical published version",async t=>{
  const dir=mkdtempSync(join(tmpdir(),"kvue-promotion-"))
  t.after(()=>rmSync(dir,{recursive:true,force:true}))
  const filename="icecreamqaq-kvue-0.0.3.tgz"
  const path=join(dir,filename)
  mkdirSync(join(dir,"package"))
  const pkg={name:"@icecreamqaq/kvue",version:"0.0.3",publishConfig:{access:"public"},
    repository:{url:"git+https://github.com/IceCream-QAQ/KVUE.git"},
    peerDependencies:{vue:"^3","@evil-kt/kjs":">=0.0.7"}}
  function pack(manifest) {
    writeFileSync(join(dir,"package/package.json"),JSON.stringify(manifest))
    execFileSync("tar",["-czf",filename,"package"],{cwd:dir})
    writeFileSync(path+".sha256",createHash("sha256").update(readFileSync(path)).digest("hex")+"  "+filename)
  }
  for (const bad of [{name:"other"},{version:"0.0.4"},{repository:{url:"other"}},{scripts:{prepublish:"test"}},
    {publishConfig:{access:"public",registry:"https://other.invalid"}}]) {
    pack({...pkg,...bad})
    assert.throws(()=>checkArchive(dir,tag))
  }
  pack(pkg)
  const artifact=checkArchive(dir,tag)
  assert.equal(await published(artifact,async()=>({status:404})),false)
  const lookup=integrity=>async()=>({status:200,json:async()=>({...pkg,dist:{integrity}})})
  assert.equal(await published(artifact,lookup(artifact.integrity)),true)
  await assert.rejects(published(artifact,lookup("different")),/different bytes/)
  await assert.rejects(published(artifact,async()=>({status:503})),/publication state/)
  writeFileSync(path,"tampered")
  assert.throws(()=>checkArchive(dir,tag))
})
