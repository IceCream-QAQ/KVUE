import assert from "node:assert/strict"
import {cpSync, mkdtempSync, realpathSync, readFileSync, rmSync, symlinkSync, writeFileSync} from "node:fs"
import {join} from "node:path"
import {tmpdir} from "node:os"
import {pathToFileURL} from "node:url"
import {createServer,preview} from "vite"
import vue from "@vitejs/plugin-vue"
import {kotlinJs} from "@evil-kt/kjs/vite"

const {chromium} = await import(process.env.KJS_PLAYWRIGHT ? pathToFileURL(process.env.KJS_PLAYWRIGHT).href : "playwright-core")
const browser = await chromium.launch({channel:"chrome",headless:true})
const temp=realpathSync(mkdtempSync(join(tmpdir(),"kvue-browser-")))
const base=import.meta.dirname
const errors=[]
let server
async function inspect(url) {
  const page=await browser.newPage()
  page.on("pageerror",e=>{ console.log("page error",e.message);errors.push(e.message) })
  page.on("console",m=>{if(m.type()==="error" || m.text().includes("[vite]")) console.log("console",m.text().slice(0,220))})
  page.on("response",r=>{ if(r.status()>=400) console.log("HTTP",r.status(),r.url()) })
  await page.goto(url,{timeout:80000})
  const state=page.locator("#state")
  await state.waitFor({timeout:60000})
  assert.equal(await state.textContent(),"Kotlin:13:ready")
  await page.locator('[data-pick="1"]').click()
  assert.equal(await state.textContent(),"Kotlin:13:Vue")
  await page.locator('[data-row="1"]').click()
  assert.equal(await state.textContent(),"Vue:29:Vue")
  await page.locator("#append").click()
  await page.locator('.el-table [data-cell="1"]').click()
  assert.equal(await state.textContent(),"Vue:29:K-002")
  return page
}
try {
  // Preview selects production mode. Restore the caller environment before
  // creating a dev server so plugin-vue can register its HMR boundary.
  const nodeEnv = process.env.NODE_ENV
  server=await preview({root:base,configFile:false,preview:{host:"127.0.0.1",port:0},logLevel:"error"})
  const production=await inspect(server.resolvedUrls.local[0])
  await production.evaluate(()=>document.querySelector("#app").__vue_app__.unmount())
  assert.equal(await production.locator("#app").innerHTML(),"")
  await production.close()
  await server.close()
  if (nodeEnv == null) delete process.env.NODE_ENV
  else process.env.NODE_ENV=nodeEnv
  console.log("Chrome production mount, typed events, v-model, table and unmount OK")
  for (const path of ["package.json","kotlin.json","src","index.html"]) cpSync(join(base,path),join(temp,path),{recursive:true})
  symlinkSync(join(base,"node_modules"),join(temp,"node_modules"),"junction")
  server=await createServer({root:temp,configFile:false,plugins:[kotlinJs(),vue()],logLevel:"error",
    optimizeDeps:{include:["vue","element-plus"]},
    server:{host:"127.0.0.1",port:0,fs:{allow:[temp,base]}}})
  await server.listen()
  assert.equal(server.config.isProduction,false)
  const page=await inspect(server.resolvedUrls.local[0])
  await page.waitForLoadState("networkidle")
  await page.evaluate(()=>window.__kvueProbe=1)
  function edit(name,a,b) {
    const path=join(temp,"src",name)
    const old=readFileSync(path,"utf8")
    assert.ok(old.includes(a))
    writeFileSync(path,old.replace(a,b))
  }
  edit("components/ShelfGrid.vue",'<section class="grid">','<section data-update="yes" class="grid">')
  await page.locator('[data-update="yes"]').first().waitFor()
  assert.equal(await page.locator("#state").textContent(),"Vue:29:K-002")
  assert.equal(await page.evaluate(()=>window.__kvueProbe),1)
  console.log("Vue HMR preserved selection, model and table")
  edit("shared/RowPicker.kt",'"index" to i,','"index" to (i + 10),')
  await page.locator('[data-pick="10"]').waitFor({timeout:15000})
  assert.equal(await page.evaluate(()=>window.__kvueProbe),1)
  assert.equal(await page.locator("#state").textContent(),"Vue:29:K-002")
  assert.equal(await page.locator('.el-table [data-cell="1"]').textContent(),"K-002")
  console.log("Generic Kotlin component updated and preserved the parent")
  edit("App.kt",'h1("Books")','h1("Library")')
  await page.getByRole("heading",{name:"Library"}).waitFor()
  assert.equal(await page.evaluate(()=>window.__kvueProbe),1)
  assert.deepEqual(errors,[])
  console.log("Kotlin HMR applied without page reload")
} finally {
  await browser.close()
  await server?.close()
  rmSync(temp,{recursive:true,force:true})
}
