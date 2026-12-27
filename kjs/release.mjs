// A promotion uses only the artifact of a successful tag run. Neither the
// working copy nor the current Gradle cache supplies any release binaries.
import assert from "node:assert/strict"
import {execFileSync} from "node:child_process"
import {createHash} from "node:crypto"
import {readFileSync} from "node:fs"
import {join,resolve} from "node:path"
import {pathToFileURL} from "node:url"

const pkg="@icecreamqaq/kvue"
const versionOf=tag=>{
  assert.match(tag,/^v\d+\.\d+\.\d+$/,"Expected a stable vX.Y.Z tag")
  return tag.slice(1)
}

export function checkSource(run,jobs,tag,sha) {
  versionOf(tag)
  assert.equal(run.repository.full_name,"IceCream-QAQ/KVUE")
  assert.equal(run.path,".github/workflows/ci.yml")
  assert.equal(run.event,"push")
  assert.equal(run.head_branch,tag)
  assert.equal(run.head_sha,sha)
  assert.equal(run.conclusion,"success")
  for (const name of ["独立 KMP 与 kjs 双栈验收","签名并发布到 Maven Central"]) {
    const job=jobs.jobs.find(job=>job.name===name)
    assert.equal(job?.conclusion,"success","Missing successful "+name)
  }
}

export function checkArchive(dir,tag) {
  const version=versionOf(tag)
  const name="icecreamqaq-kvue-"+version+".tgz"
  const path=join(dir,name)
  const bytes=readFileSync(path)
  const hash=algorithm=>createHash(algorithm).update(bytes)
  assert.equal(readFileSync(path+".sha256","utf8").trim(),hash("sha256").digest("hex")+"  "+name)
  const manifest=JSON.parse(execFileSync("tar",["-xOzf",path,"package/package.json"],{encoding:"utf8"}))
  assert.equal(manifest.name,pkg)
  assert.equal(manifest.version,version)
  assert.equal(manifest.private,undefined)
  assert.equal(manifest.publishConfig?.access,"public")
  assert.equal(manifest.publishConfig?.registry,undefined)
  assert.equal(manifest.scripts,undefined)
  assert.ok(manifest.peerDependencies?.vue && manifest.peerDependencies["@evil-kt/kjs"])
  return {path,version,integrity:"sha512-"+hash("sha512").digest("base64")}
}

export async function published(artifact,request=fetch) {
  const response=await request("https://registry.npmjs.org/"+encodeURIComponent(pkg)+"/"+artifact.version,
    {signal:AbortSignal.timeout(20000),redirect:"error"})
  if(response.status===404)return false
  assert.equal(response.status,200,"Could not determine npm publication state")
  const metadata=await response.json()
  assert.equal(metadata.name,pkg)
  assert.equal(metadata.version,artifact.version)
  assert.equal(metadata.dist.integrity,artifact.integrity,"Published version has different bytes")
  return true
}

if(process.argv[1] && import.meta.url===pathToFileURL(resolve(process.argv[1])).href){
  const [operation,tag]=process.argv.slice(2)
  const metadata=file=>JSON.parse(readFileSync(file,"utf8"))
  if(operation==="source"){
    checkSource(metadata("run.json"),metadata("jobs.json"),tag,metadata("commit.json").sha)
  }else{
    assert.equal(operation,"verify")
    const artifact=checkArchive("incoming",tag)
    console.log(await published(artifact)?"published":"ready")
  }
}
