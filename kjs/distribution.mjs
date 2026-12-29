import assert from "node:assert/strict"
import {execFileSync} from "node:child_process"
import {mkdtempSync,readFileSync,rmSync} from "node:fs"
import {join} from "node:path"
import {tmpdir} from "node:os"

export const roles={
  "kvue-runtime-js":"klib", "kvui-js":"klib", "kvue-ksp":"ksp", "kvue-codegen-core":"ksp",
  "kvue-compiler-plugin":"compiler", "kvue-diagnostics-core-jvm":"shared"
}
const group="com.icecreamqaq.kvue"
const read=file=>JSON.parse(readFileSync(file,"utf8"))

// The Maven repository is the only input for framework binaries. For a
// snapshot, resolve the build named by metadata, never the first matching file.
export function mavenFile(repository,name,version,ext) {
  if (!Object.hasOwn(roles,name) || !/^\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?$/.test(version) ||
      !["jar","klib","module"].includes(ext)) throw Error("Unexpected Maven artifact "+name+" "+version+" "+ext)
  const dir=join(repository,group.replaceAll(".","/"),name,version)
  let fileVersion=version
  if (version.endsWith("-SNAPSHOT")) {
    const meta=readFileSync(join(dir,"maven-metadata.xml"),"utf8")
    const timestamp=meta.match(/<timestamp>(\d{8}\.\d{6})<\/timestamp>/)?.[1]
    const number=meta.match(/<buildNumber>(\d+)<\/buildNumber>/)?.[1]
    assert.ok(timestamp && number,"Missing snapshot metadata for "+name)
    fileVersion=version.slice(0,-8)+timestamp+"-"+number
  }
  return join(dir,name+"-"+fileVersion+"."+ext)
}

function producer(repository,version) {
  const source=(name,ext)=>mavenFile(repository,name,version,ext)
  const dependency=(from,group,module)=>{
    const file=source(from,"module")
    const components=read(file).variants.flatMap(v=>v.dependencies??[])
    const versions=new Set(components.filter(d=>d.group===group&&d.module===module).map(d=>d.version?.requires))
    assert.ok(versions.size===1 && [...versions][0],"Missing or ambiguous "+module+" in "+file)
    return [...versions][0]
  }
  // Read the actual compiler version rather than inferring it from the
  // Kotlin version of the Gradle plugin or the target kjs application.
  const kotlin=new Set()
  const staging=mkdtempSync(join(tmpdir(),"kvue-manifest-"))
  try {
    for(const name of ["kvue-runtime-js","kvui-js"]){
      const file=source(name,"klib")
      const manifest=join(staging,"default/manifest")
      rmSync(manifest,{force:true})
      execFileSync("jar",["xf",file,"default/manifest"],{cwd:staging})
      const text=readFileSync(manifest,"utf8")
      assert.match(text,/^builtins_platform=JS$/m,file)
      const compiler=text.match(/^compiler_version=(.+)$/m)?.[1].trim()
      assert.ok(compiler,"Missing compiler_version in "+file)
      kotlin.add(compiler)
    }
  }finally{rmSync(staging,{recursive:true,force:true})}
  assert.equal(kotlin.size,1,"Conflicting KVUE JS KLIB compiler versions")
  return {kotlin:[...kotlin][0],
    kspApi:dependency("kvue-ksp","com.google.devtools.ksp","symbol-processing-api"),
    annotations:dependency("kvue-runtime-js","com.evil-kt.kjs","kjs-annotations")}
}

export function distribution(repository,pkg,parts){
  const {kotlin,ksp}=pkg.kjs
  return {version:pkg.version,producer:producer(repository,pkg.version),
    consumer:{kotlin,ksp,compilerPlugin:"kvue-compiler-plugin"},parts}
}

export function verifyDistribution(pkg,graph){
  assert.equal(graph.version,pkg.version,"KVUE version")
  assert.equal(graph.producer.kotlin,"2.3.21","KLIB producer Kotlin")
  assert.equal(graph.producer.kspApi,"2.3.12","KSP processor API")
  assert.equal(graph.producer.annotations,"0.0.7","kjs-annotations")
  assert.equal(graph.consumer.kotlin,"2.5.0","kjs consumer Kotlin")
  assert.equal(graph.consumer.ksp,"2.3.15","kjs consumer KSP")
  assert.equal(graph.consumer.compilerPlugin,"kvue-compiler-plugin","kjs compiler plugin variant")
  assert.equal(pkg.kjs.kotlin,graph.consumer.kotlin,"Kotlin manifest")
  assert.equal(pkg.kjs.ksp,graph.consumer.ksp,"KSP manifest")
  const seen=new Set(),paths=new Set()
  for(const {artifact,path,sha256} of graph.parts){
    assert.ok(!seen.has(artifact)&&!paths.has(path),"Duplicate component "+artifact+" at "+path)
    seen.add(artifact)
    paths.add(path)
    assert.match(sha256,/^[a-f0-9]{64}$/,path)
    assert.equal(pkg.kjs.integrity[path],sha256,"Digest mismatch "+artifact+" at "+path)
    if(artifact.startsWith(group+":")){
      const [,name,version]=artifact.split(":")
      assert.ok(Object.hasOwn(roles,name),"Unexpected compiler or library "+artifact)
      assert.equal(version,pkg.version,artifact)
      assert.equal(path,roles[name]+"/"+name+"-"+version+(roles[name]==="klib"?".klib":".jar"),artifact)
    }
  }
  for(const name of Object.keys(roles))
    assert.ok(seen.has(group+":"+name+":"+pkg.version),"Missing "+name)
  for(const name of ["kotlinpoet-ksp","kotlinpoet-jvm"])
    assert.ok([...seen].some(id=>id.startsWith("com.squareup:"+name+":")),"Missing "+name)
  for(const path of pkg.kjs.plugins)
    assert.ok(paths.has(path.replace(/^\.\//,"")),"Missing "+path)
  assert.deepEqual([...paths].sort(),Object.keys(pkg.kjs.integrity).sort(),"Missing distribution files")
}
