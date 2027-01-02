import { execFileSync } from "node:child_process"
import { createHash } from "node:crypto"
import { copyFileSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs"
import { basename, dirname, join, resolve } from "node:path"
import { distribution, roles, verifyDistribution, mavenFile } from "./distribution.mjs"
import { tmpdir } from "node:os"

const [version, repository, output, ...poet] = process.argv.slice(2)
const dir = import.meta.dirname
if (!/^\d+\.\d+\.\d+(-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?$/.test(version) || !repository || !output)
  throw Error("Use ./gradlew packKjs with a valid project version")
const pkg = JSON.parse(readFileSync(join(dir,"package.json")))
// The source template is private. Only the assembled archive is distributable.
delete pkg.private
pkg.version = version
const parts = [], integrity = pkg.kjs.integrity = {}
const stage = mkdtempSync(join(tmpdir(),"kvue-npm-"))
function add(source, path, artifact) {
  const file = join(stage,path)
  if (path in integrity) throw Error("Duplicate KVUE artifact: " + path)
  mkdirSync(dirname(file), {recursive:true})
  copyFileSync(source,file)
  const sha256 = createHash("sha256").update(readFileSync(file)).digest("hex")
  integrity[path] = sha256
  parts.push({artifact,path,sha256})
}
try {
  for (const [id,role] of Object.entries(roles)) {
    const name = id+"-"+version+(role==="klib"?".klib":".jar")
    add(mavenFile(repository,id,version,role==="klib"?"klib":"jar"),role+"/"+name,"com.icecreamqaq.kvue:"+id+":"+version)
  }
  for (const id of ["kotlinpoet-ksp","kotlinpoet-jvm"]) {
    const files = poet.filter(file=>basename(file).startsWith(id+"-"))
    if (files.length!==1) throw Error("Missing or ambiguous dependency: "+id)
    const name = basename(files[0])
    add(files[0],"ksp/"+name,"com.squareup:"+id+":"+name.slice(id.length+1,-4))
  }
  // kjs.integrity is a closed list of artifacts loaded by the kjs host.
  // The Vite entry is loaded separately by the consumer's vite.config.
  const viteFiles = ["vite/index.mjs","vite/compiler.mjs","vite/index.d.mts"]
  mkdirSync(join(stage,"vite"))
  for (const file of viteFiles) copyFileSync(join(dir,file),join(stage,file))
  for (const path of pkg.kjs.plugins.map(file=>file.slice(2)))
    add(join(dir,path),path,"KVUE/"+path)
  for (const file of ["LICENSE","NOTICE","THIRD-PARTY-NOTICES.md"]) copyFileSync(resolve(dir,"..",file),join(stage,file))
  copyFileSync(join(dir,"KJS-LICENSE"),join(stage,"KJS-LICENSE"))
  writeFileSync(join(stage,"README.md"),readFileSync(join(dir,"package-readme.md"),"utf8")
    .replace("$KVUE_VERSION",version))
  const write = (file, data) => writeFileSync(join(stage,file), JSON.stringify(data,null,2)+"\n")
  write("package.json",pkg)
  const graph=distribution(resolve(repository),pkg,parts)
  verifyDistribution(pkg,graph)
  write("distribution.json",graph)
  mkdirSync(output,{recursive:true})
  const [packed] = JSON.parse(execFileSync("npm",["pack","--json","--ignore-scripts","--pack-destination",output],
    {cwd:stage, encoding:"utf8"}))
  const paths = new Set(packed.files.map(file=>file.path))
  for (const file of ["package.json","distribution.json","LICENSE","NOTICE","THIRD-PARTY-NOTICES.md","KJS-LICENSE","README.md",...viteFiles,...Object.keys(integrity)])
    if (!paths.has(file)) throw Error("Missing file in KVUE npm package: " + file)
  const archive = join(output, packed.filename)
  const checksum = createHash("sha256").update(readFileSync(archive)).digest("hex")
  writeFileSync(archive+".sha256",checksum+"  "+packed.filename+"\n")
  console.log("Packed",pkg.name+"@"+version,archive,checksum)
} finally {
  rmSync(stage,{recursive:true,force:true})
}
