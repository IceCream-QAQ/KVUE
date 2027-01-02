// Consumers live outside the producer. Each has its own dependencies and a
// copy of the shared Kotlin example. Only built artifacts cross the boundary.
import assert from "node:assert/strict"
import {createRequire} from "node:module"
import {mavenFile,verifyDistribution} from "./distribution.mjs"
import { execFileSync } from "node:child_process"
import { createHash } from "node:crypto"
import { copyFileSync, cpSync, lstatSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, realpathSync, rmSync, symlinkSync, writeFileSync } from "node:fs"
import { tmpdir } from "node:os"
import { extname, join, resolve } from "node:path"
import { parseArgs } from "node:util"

const {values: args} = parseArgs({options: {
  browser: {type:"boolean"}, offline: {type:"boolean"}, "pack-only": {type:"boolean"}, "verify-only": {type:"boolean"},
  consumers: {type:"string"}, "kjs-release": {type:"string"}
}})
assert.ok(!(args["pack-only"] && args["verify-only"]), "Choose either --pack-only or --verify-only")
const local = args["kjs-release"] && resolve(args["kjs-release"])
const annotations = local && join(local,"maven/repository")
const home = resolve(import.meta.dirname, "..")
const demo = join(home, "kjs/demo")
const artifacts = join(home, "build/dual")
const maven = process.env.KVUE_INPUT_MAVEN ? resolve(process.env.KVUE_INPUT_MAVEN) : join(artifacts,"maven")
const version = process.env.ORG_GRADLE_PROJECT_kvueVersion || readFileSync(join(home,"gradle/kvue.version"), "utf8").trim()
const env = {...process.env, ...(args.offline ? {npm_config_offline:"true", KJS_OFFLINE:"1"} : {})}
const run = (cwd, command, ...argv) => execFileSync(command, argv, {cwd, stdio:"inherit", env})
const wrapper = process.platform === "win32" ? "gradlew.bat" : "gradlew"
const gradle = (cwd, ...tasks) => run(cwd, join(cwd,wrapper), "--no-daemon", "--max-workers=3", "--console=plain",
  ...(args.offline ? ["--offline"] : []),
  ...(annotations && cwd === home ? ["-Pkjs.annotationsRepo="+annotations] : []),
  "-PkvueVersion=" + version, ...tasks)
const hash = file => createHash("sha256").update(readFileSync(file)).digest("hex")
const read = file => JSON.parse(readFileSync(file,"utf8"))
const cliVersion = read(join(demo,"app/package.json")).devDependencies["@evil-kt/kjs"]
const copy = (from, to, names) => {
  for (const name of names) cpSync(join(from,name),join(to,name),{recursive:true})
}

if (!args["verify-only"]) gradle(home, "packKjs", ":kvue-codegen-core:test", ":kvue-runtime:compileTestKotlinJs")
if (args["pack-only"]) process.exit(0)

const archive = "icecreamqaq-kvue-" + version + ".tgz"
const tgz = join(artifacts, "npm", archive)
assert.equal(readFileSync(tgz+".sha256","utf8").trim(), hash(tgz)+"  "+archive)
const root = args.consumers ? resolve(args.consumers) : realpathSync(mkdtempSync(join(tmpdir(),"kvue-dual-")))
if (args.consumers) mkdirSync(root) // Refuse to mix in files from an earlier verification.
const app = join(root, "app")
const kmp = join(root, "kmp")
const repo = join(kmp, "vendor/maven")
console.log("Independent consumers",root)

function stage() {
  copy(join(demo,"app"), app, ["src","index.html","kotlin.json","vite.config.ts","verify.mjs","browser.mjs","incremental.mjs","reject.mjs"])
  const pkg = read(join(demo,"app/package.json"))
  pkg.dependencies["@icecreamqaq/kvue"] = "file:vendor/" + archive
  mkdirSync(join(app,"vendor"))
  copyFileSync(tgz,join(app,"vendor",archive))
  if (local) {
    const cli = `evil-kt-kjs-${cliVersion}.tgz`
    copyFileSync(join(local,"npm",cli),join(app,"vendor",cli))
    pkg.devDependencies["@evil-kt/kjs"] = "file:vendor/"+cli
    const kotlin = read(join(home,"kjs/package.json")).kjs.kotlin
    const stdlib = `evil-kt-stdlib-${cliVersion}-${kotlin}.tgz`
    copyFileSync(join(local,"npm",stdlib),join(app,"vendor",stdlib))
    pkg.devDependencies["@evil-kt/stdlib"] = "file:vendor/"+stdlib
  }
  writeFileSync(join(app,"package.json"), JSON.stringify(pkg,null,2)+"\n")

  copy(join(demo,"kmp"),kmp,["src","browser.mjs","reject.mjs","settings.gradle.kts","build.gradle.kts","package.json"])
  copy(home,kmp,["gradlew","gradlew.bat","gradle/wrapper"])
  copyFileSync(join(app,"verify.mjs"), join(kmp,"verify.mjs"))
  for(const dir of [app,kmp])copyFileSync(join(demo,"RejectPicker.kt.txt"),join(dir,"RejectPicker.kt.txt"))
  cpSync(join(app,"src/shared"), join(kmp,"src/jsMain/kotlin/shared"), {recursive:true})
  if (annotations) cpSync(join(annotations,"com/evil-kt/kjs"),join(repo,"com/evil-kt/kjs"),{recursive:true})
  const group = "com/icecreamqaq/kvue"
  for (const module of readdirSync(join(maven,group))) {
    const from = join(maven,group,module,version)
    cpSync(from,join(repo,group,module,version),{recursive:true})
  }
  writeFileSync(join(kmp,"gradle.properties"),"kvueVersion="+version+"\nkvueRepo=vendor/maven\n")
}

function checkPackages() {
  const pkg = join(app,"node_modules/@icecreamqaq/kvue")
  assert.ok(!lstatSync(pkg).isSymbolicLink(), "KVUE must be installed from the tarball")
  const manifest = read(join(pkg,"package.json"))
  const graph = read(join(pkg,"distribution.json"))
  assert.equal(read(join(app,"node_modules/@evil-kt/kjs/package.json")).version, cliVersion)
  if (!local && process.env.GITHUB_ACTIONS === "true") {
    const installed = read(join(app,"package-lock.json")).packages["node_modules/@evil-kt/kjs"]
    assert.equal(installed.version,cliVersion)
    assert.equal(new URL(installed.resolved).origin,"https://registry.npmjs.org")
    assert.ok(!lstatSync(join(app,"node_modules/@evil-kt/kjs")).isSymbolicLink())
    console.log("Verified public npm CLI",installed.resolved)
  }
  assert.equal(manifest.version,version)
  assert.ok(!manifest.private)
  verifyDistribution(manifest,graph)
  const host=createRequire(join(app,"package.json"))
  const framework=createRequire(join(pkg,"package.json"))
  assert.equal(framework.resolve("vue"),host.resolve("vue"),"Duplicate Vue runtime")
  const checked = new Set()
  for (const item of graph.parts) {
    const actual = hash(join(pkg,item.path))
    assert.equal(actual,item.sha256,item.path)
    assert.equal(actual,manifest.kjs.integrity[item.path],item.path)
    if (!item.artifact.startsWith("com.icecreamqaq.kvue:")) continue
    const [,id,release] = item.artifact.split(":")
    assert.equal(release,version)
    assert.equal(actual,hash(mavenFile(repo,id,version,extname(item.path).slice(1))),id)
    checked.add(id)
  }
  assert.deepEqual(checked,new Set(["kvue-runtime-js","kvui-js","kvue-ksp","kvue-codegen-core","kvue-compiler-plugin","kvue-diagnostics-core-jvm"]))
  console.log("Matched six KVUE artifacts across Maven and npm",version)
}

try {
  stage()
  gradle(kmp,"verifyArtifacts","compileProductionExecutableKotlinJs")
  for (const consumer of [kmp,app]) run(consumer,"npm","install","--ignore-scripts","--no-audit","--no-fund")
  checkPackages()
  run(kmp,"npm","run","verify")
  for (const task of ["check","build","verify"]) run(app,"npm","run",task)
  const runtime=createRequire(join(app,".kjs/current/shelf.mjs"))
  const host=createRequire(join(app,"package.json"))
  assert.equal(runtime.resolve("@evil-kt/stdlib/per-file"),host.resolve("@evil-kt/stdlib/per-file"))
  const generated = "dual/RowPickerKVueGenerated.kt"
  assert.equal(hash(join(kmp,"build/generated/ksp/js/jsMain/kotlin/__kvue__",generated)),
    hash(join(app,".kjs/current/generated",generated)), "Different KSP output for RowPicker")
  const types = readFileSync(join(app,".kjs/current/kotlin_shelf/dual/Entry.export.d.mts"),"utf8")
  const refs = readFileSync(join(app,".kjs/current/kotlin_shelf/dual/NativeRows.export.d.mts"),"utf8")
  assert.match(refs,/existing\(\): import\("vue"\)\.Ref<number>/)
  assert.match(types,/recordProbe\(\):.*meta:.*pages: number/)
  // Resolve actual .d.mts exports, without the Vite or IDEA Kotlin resolver.
  copyFileSync(join(demo,"PropertyRefs.mts"),join(app,".kjs/PropertyRefs.mts"))
  run(app,process.execPath,join(app,"node_modules/typescript/bin/tsc"),
      "--ignoreConfig","--noEmit","--strict","--module","nodenext","--target","es2022",".kjs/PropertyRefs.mts")
  console.log("TS 6 verified named Vue references, watch inference and readonly fields")
  for(const dir of [app,kmp])run(dir,process.execPath,"reject.mjs")
  if (args.browser) for (const consumer of [kmp,app]) run(consumer,process.execPath,"browser.mjs")
  // Exercise the Vite entry from the exact archive that passed the checks
  // above, in a separate Kotlin project with no pre-generated source.
  const sfc = join(root,"sfc")
  copy(join(demo,"sfc"),sfc,["index.html","main.js","ssr.js","kotlin.json","vite.config.mjs",
    "verify.mjs","reject.mjs","browser.mjs","compiler.test.mjs"])
  cpSync(join(demo,"sfc/src"),join(sfc,"src"),{recursive:true,filter:file=>!file.endsWith(".kvue-sfc")})
  const sample = read(join(demo,"sfc/package.json"))
  const installed = read(join(app,"package.json"))
  sample.dependencies["@icecreamqaq/kvue"] = installed.dependencies["@icecreamqaq/kvue"]
  sample.devDependencies["@evil-kt/kjs"] = installed.devDependencies["@evil-kt/kjs"]
  writeFileSync(join(sfc,"package.json"),JSON.stringify(sample,null,2)+"\n")
  symlinkSync(join(app,"node_modules"),join(sfc,"node_modules"),"junction")
  symlinkSync(join(app,"vendor"),join(sfc,"vendor"),"junction")
  run(sfc,"npm","test")
  if (args.browser) run(sfc,process.execPath,"browser.mjs")
  console.log("Verified independent KVUE consumers, identical KSP output, generic slots and events")
} finally {
  if (!args.consumers) rmSync(root,{recursive:true,force:true})
}
