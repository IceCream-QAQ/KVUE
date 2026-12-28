// Run after packKjs. Use a fresh workspace so neither TS nor Vue can
// accidentally resolve source declarations from the framework checkout.
import {cpSync,existsSync,mkdirSync,mkdtempSync,readFileSync,rmSync,writeFileSync} from "node:fs"
import {tmpdir} from "node:os"
import {join,resolve} from "node:path"
import {execFileSync} from "node:child_process"
import {exportVue} from "../../export-vue.mjs"

const home=resolve(import.meta.dirname,"../../..")
const cli=process.argv[2] && resolve(process.argv[2])
if(!cli || !existsSync(cli)) throw Error("Pass the kjs archive containing projectExports")
const version=process.env.ORG_GRADLE_PROJECT_kvueVersion || readFileSync(join(home,"gradle/kvue.version"),"utf8").trim()
const temp=mkdtempSync(join(tmpdir(),"kvue-exports-"))
const run=(cwd,cmd,...args)=>execFileSync(cmd,args,{cwd,stdio:"inherit"})
const save=(dir,file,content)=>writeFileSync(join(dir,file),typeof content==="string"?content:JSON.stringify(content))
const kmp=join(temp,"kmp"), js=join(temp,"app")
const demo=resolve(import.meta.dirname,"..")
const source=join(demo,"app/src/shared/RowPicker.kt")
const repo=join(home,"build/dual/maven")
try {
  for (const dir of [js,kmp]) {
    mkdirSync(dir)
    for(const file of ["check.mts","Control.vue","Negative.vue","Consumer.vue","verify.mjs"])
      cpSync(join(import.meta.dirname,file),join(dir,file))
  }
  const dependencies={vue:"3.5.44","@vitejs/plugin-vue":"6.1.2",vite:"8.4.4",typescript:"6.0.3",
    "playwright-core":"1.56.1",...process.env.VUE_TSC?{}:{"vue-tsc":"3.3.14"}}
  save(temp,"package.json",{private:true,type:"module",dependencies})
  const install=dir=>run(dir,"npm","install","--ignore-scripts","--no-audit","--no-fund")
  install(temp)
  for(const file of ["gradlew","gradlew.bat","gradle/wrapper"]) cpSync(join(home,file),join(kmp,file),{recursive:true})
  cpSync(join(demo,"kmp/settings.gradle.kts"),join(kmp,"settings.gradle.kts"))
  save(kmp,"build.gradle.kts",readFileSync(join(demo,"kmp/build.gradle.kts"),"utf8").replace("nodejs()","useEsModules(); nodejs()"))
  save(kmp,"gradle.properties","kvueVersion="+version+"\nkvueRepo="+repo.replaceAll("\\","/")+"\n")
  cpSync(source,join(kmp,"src/jsMain/kotlin/RowPicker.kt"))
  run(kmp,join(kmp,process.platform==="win32"?"gradlew.bat":"gradlew"),"--no-daemon","--max-workers=2",
    ...process.env.KJS_OFFLINE==="1"?["--offline"]:[],"compileProductionExecutableKotlinJs")
  exportVue(join(kmp,"build/generated/ksp/js/jsMain/kotlin"),
    join(kmp,"build/compileSync/js/main/productionExecutable/kotlin/dual-kmp.mjs"),join(kmp,"widgets.mjs"))
  run(kmp,process.execPath,"verify.mjs")

  cpSync(cli,join(js,"kjs.tgz"))
  cpSync(join(home,"build/dual/npm/icecreamqaq-kvue-"+version+".tgz"),join(js,"kvue.tgz"))
  save(js,"package.json",{private:true,type:"module",dependencies:{"@evil-kt/kjs":"file:kjs.tgz",
    "@icecreamqaq/kvue":"file:kvue.tgz",vue:dependencies.vue,typescript:dependencies.typescript,vite:dependencies.vite}})
  save(js,"kotlin.json",{name:"widgets",platform:"browser"})
  cpSync(source,join(js,"src/RowPicker.kt"))
  save(js,"src/Identity.kt","package dual\nfun pickerDefinition(): dynamic = RowPickerVue.definition.vue\n")
  install(js)
  run(js,process.execPath,"--input-type=module","-e",
    'import {compileProject} from "./node_modules/@evil-kt/kjs/tool/compile.mjs";await compileProject(process.cwd())')
  for(const name of ["widgets.mjs","widgets.d.mts"]) save(js,name,'export * from "./.kjs/current/widgets.mjs"\n')
  run(js,process.execPath,"verify.mjs")
  if (process.argv.includes("--roundtrip")) {
    const {matrix}=await import("./matrix.mjs")
    matrix({home,temp,kmp,js,run,save})
  }
} finally { rmSync(temp,{force:true,recursive:true}) }
