// Replay the same jsTest methods through a separately installed kjs consumer.
// The Gradle XML inventory prevents "green" runs that silently omit methods.
import assert from "node:assert/strict"
import {copyFileSync,mkdirSync,mkdtempSync,readFileSync,readdirSync,realpathSync,rmSync,symlinkSync,writeFileSync} from "node:fs"
import {tmpdir} from "node:os"
import {dirname,join,resolve} from "node:path"
import {pathToFileURL} from "node:url"
import {createRequire} from "node:module"

const [consumer,library,report]=process.argv.slice(2)
if(!consumer||!library) throw Error("Usage: node kjs/parity.mjs <installed consumer> <kotlin-test-js.klib> [result.json]")
const repo=resolve(import.meta.dirname,"..")
const modules=realpathSync(join(consumer,"node_modules"))
const load=createRequire(join(resolve(consumer),"package.json"))
const {build,preview}=await import(pathToFileURL(load.resolve("vite")))
const {chromium}=await import(pathToFileURL(process.env.KJS_PLAYWRIGHT||load.resolve("playwright-core")))
const cli=join(modules,"@evil-kt/kjs")
const {projectAt}=await import(pathToFileURL(join(cli,"tool/index.mjs")))
const {compileEnvironment}=await import(pathToFileURL(join(cli,"tool/compile.mjs")))
const root=realpathSync(mkdtempSync(join(tmpdir(),"kvue-parity-")))
const read=file=>readFileSync(file,"utf8")
const put=(file,text)=>{const path=join(root,file);mkdirSync(dirname(path),{recursive:true});writeFileSync(path,text)}
const results=[]
const names=new Set()
const calls=[]
let browser,server,phase="inventory"
try {
  const expected=new Set()
  for(const product of ["kvue-runtime","kvui"]){
    const src=join(repo,product,"src/jsTest/kotlin")
    const xml=join(repo,product,"build/test-results/jsBrowserTest")
    for(const file of readdirSync(xml).filter(n=>n.endsWith(".xml"))){
      const text=read(join(xml,file))
      assert.doesNotMatch(text,/<(?:failure|error|skipped)\b/,file)
      for(const [entry] of text.matchAll(/<testcase\b[^>]*>/g)){
        const method=entry.match(/\bname="([^"[]+)/)?.[1]
        const type=entry.match(/\bclassname="([^"]+)"/)?.[1].split(".").at(-1)
        assert.ok(method && type,entry)
        expected.add(type+"."+method)
      }
    }
    for(const file of readdirSync(src,{recursive:true}).filter(n=>n.endsWith(".kt")).sort()){
      const code=read(join(src,file))
      const cases=[...code.matchAll(/@Test\s+fun\s+(\w+)\s*\(\s*\)/g)]
      assert.equal(cases.length,(code.match(/@Test\b/g)||[]).length,"Unsupported test declaration: "+file)
      const pkg=code.match(/^package\s+(.+)$/m)?.[1]
      const type=file.split(/[\\/]/).at(-1).slice(0,-3)
      for(const [,method] of cases){
        const key=type+"."+method
        assert.ok(!names.has(key),"Duplicate case "+key)
        names.add(key)
        calls.push("    "+calls.length+" -> "+pkg+"."+type+"()."+method+"()")
      }
      // Keep the source line numbers for compiler diagnostics.
      put(join("src",product,file),code.replace(/^import kotlin\.test\.Test\s*$/gm,line=>line.replace(/[^\n]/g,"")).replace(/@Test\b/g,"     "))
    }
  }
  assert.ok(names.size>0)
  assert.deepEqual(names,expected,"KMP and kjs method names differ")
  console.log("Matched",names.size,"KMP browser tests")
  symlinkSync(modules,join(root,"node_modules"),"junction")
  copyFileSync(join(consumer,"package.json"),join(root,"package.json"))
  copyFileSync(library,join(root,"kotlin-test.klib"))
  put("kotlin.json",JSON.stringify({name:"parity",platform:"browser",localKlibs:["kotlin-test.klib"]}))
  put("src/Parity.kt",["package parity","@OptIn(kotlin.js.ExperimentalJsExport::class)",
    "@JsExport fun runCase(i:Int):dynamic = when(i) {",...calls,'    else -> error("Unknown test")',"}"].join("\n"))
  phase="compile"
  const project=projectAt(root)
  const dir=realpathSync(join(modules,"@icecreamqaq/kvue/klib"))
  project.tools.friends=readdirSync(dir).filter(f=>f.endsWith(".klib")).map(f=>join(dir,f))
  await compileEnvironment(project,true)
  phase="bundle"
  put("index.html",'<link rel="icon" href="data:,"><body><script type="module">import {runCase} from "./.kjs/current/parity.mjs";window.runCase=runCase</script></body>')
  await build({root,configFile:false,build:{minify:false},logLevel:"warn"})
  server=await preview({root,configFile:false,preview:{port:0,host:"127.0.0.1"}})
  browser=await chromium.launch(process.env.CHROME_BIN?{executablePath:process.env.CHROME_BIN}:{channel:"chrome"})
  const page=await browser.newPage()
  await page.addInitScript(()=>{globalThis.__kvueNativeRefs=true})
  let errors=[]
  page.on("pageerror",e=>errors.push(e.message))
  phase="browser"
  for(const [i,name] of [...names].entries()){
    errors=[]
    try {
      await page.goto(server.resolvedUrls.local[0])
      await page.waitForFunction(()=>typeof window.runCase==="function",undefined,{timeout:10000})
      await page.evaluate(async i=>Promise.race([Promise.resolve(window.runCase(i)),
        new Promise((_,reject)=>setTimeout(()=>reject(Error("test timeout")),15000))]),i)
    }catch(e){errors.push(String(e))}
    console.log(errors.length?"FAIL":"PASS",name,...errors)
    results.push({name,errors})
  }
  assert.equal(results.length,names.size)
  const failed=results.filter(c=>c.errors.length)
  assert.deepEqual(failed,[])
  phase="passed"
  console.log("PASS KMP and kjs",results.length,"/"+names.size)
}finally{
  if(report)writeFileSync(report,JSON.stringify({phase,tests:[...names],results},null,2))
  await browser?.close()
  if(server){server.httpServer.closeAllConnections();await server.close()}
  rmSync(root,{force:true,recursive:true,maxRetries:4})
}
