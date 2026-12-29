// Publish the original tag archive. The build and the npm upload share
// one workflow identity, including for a retry of just the npm jobs.
import assert from "node:assert/strict"
import {execFileSync} from "node:child_process"
import {createHash} from "node:crypto"
import {appendFileSync,readFileSync} from "node:fs"
import {join,resolve} from "node:path"
import {pathToFileURL} from "node:url"

const pkg="@icecreamqaq/kvue"
const repository="IceCream-QAQ/KVUE"
const npmJobs=new Set(["核验 npm 标签归档","发布 npm 正式包"])
const versionOf=tag=>{
  assert.match(tag,/^v(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)$/,"Expected a stable vX.Y.Z tag")
  return tag.slice(1)
}

export function checkSource(run,jobs,tag,sha) {
  versionOf(tag)
  assert.equal(run.repository.full_name,repository)
  assert.equal(run.path,".github/workflows/ci.yml")
  assert.equal(run.event,"push")
  assert.equal(run.head_branch,tag)
  assert.equal(run.head_sha,sha)
  // A previous tag run can have failed *after* publishing to Central.
  // A manual npm recovery must not need to repeat that publication.
  if (run.conclusion!=="success") {
    assert.equal(run.conclusion,"failure")
    const failed=jobs.jobs.filter(job=>!["success","skipped"].includes(job.conclusion))
    assert.ok(failed.length && failed.every(job=>npmJobs.has(job.name) && job.conclusion==="failure"),
      "Only failed npm jobs can be recovered from this run")
  }
  for (const name of ["独立 KMP 与 kjs 双栈验收","签名并发布到 Maven Central"]) {
    const job=jobs.jobs.find(job=>job.name===name)
    assert.equal(job?.conclusion,"success","Missing successful "+name)
  }
}

// For a same-run promotion the whole workflow cannot yet be successful.
// The dependency on central is authoritative. Manual runs must instead
// prove that the selected completed run published the same tag and commit.
export function promotion(env,get) {
  const {GITHUB_REPOSITORY:repo,GITHUB_EVENT_NAME:event,GITHUB_REF:ref,GITHUB_SHA:sha}=env
  assert.equal(repo,repository)
  const automatic=event==="push"
  if (!automatic) assert.equal(event,"workflow_dispatch")
  const tag=automatic?env.GITHUB_REF_NAME:env.TAG
  const runId=automatic?env.GITHUB_RUN_ID:env.RUN_ID
  versionOf(tag)
  assert.match(runId,/^[1-9]\d*$/,"Expected a tag run ID")
  const publish=automatic || env.PUBLISH==="true"
  if (automatic) assert.equal(env.CENTRAL_RESULT,"success","Central must succeed first")
  const tagRef="refs/tags/"+tag
  if (publish || ref!=="refs/heads/master") assert.equal(ref,tagRef,"Select the release tag for publishing")
  const commit=get("commits/"+tagRef).sha
  assert.match(commit,/^[0-9a-f]{40}$/)
  if (ref===tagRef) assert.equal(commit,sha,"Release tag moved")
  if (!automatic) {
    const source="actions/runs/"+runId
    const run=get(source)
    assert.equal(String(run.id),runId)
    assert.equal(run.status,"completed")
    checkSource(run,get(source+"/jobs?per_page=100"),tag,commit)
  }
  return {tag,runId,publish,commit}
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
  assert.equal(manifest.repository?.url,`git+https://github.com/${repository}.git`)
  assert.deepEqual(manifest.publishConfig,{access:"public"})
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
  if(operation==="promotion"){
    const get=path=>JSON.parse(execFileSync("gh",["api","repos/"+repository+"/"+path],{encoding:"utf8"}))
    const {tag,runId,publish,commit}=promotion(process.env,get)
    appendFileSync(process.env.GITHUB_OUTPUT,`tag=${tag}\nrun_id=${runId}\npublish=${publish}\n`)
    console.log("KVUE",tag,"commit",commit,"source run",runId,publish?"publish if missing":"verify only")
  }else if(operation==="source"){
    checkSource(metadata("run.json"),metadata("jobs.json"),tag,metadata("commit.json").sha)
  }else{
    assert.equal(operation,"verify")
    const artifact=checkArchive("incoming",tag)
    console.log(await published(artifact)?"published":"ready")
  }
}
