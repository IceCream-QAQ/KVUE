import assert from "node:assert/strict"
import {cpSync, mkdtempSync, readFileSync, realpathSync, rmSync, symlinkSync, writeFileSync} from "node:fs"
import {tmpdir} from "node:os"
import {join} from "node:path"
import {pathToFileURL} from "node:url"
import {createServer} from "vite"
import vue from "@vitejs/plugin-vue"
import {kotlinJs} from "@evil-kt/kjs/vite"
import {kvueSfc} from "@icecreamqaq/kvue/vite"

const {chromium} = await import(process.env.KJS_PLAYWRIGHT ? pathToFileURL(process.env.KJS_PLAYWRIGHT).href : "playwright-core")
const base = import.meta.dirname
const root = realpathSync(mkdtempSync(join(tmpdir(),"kvue-sfc-")))
const errors = []
let browser, server
try {
  for (const name of ["package.json","kotlin.json","src","main.js","index.html"])
    cpSync(join(base,name), join(root,name), {recursive:true,filter:path=>!path.endsWith(".kvue-sfc")})
  symlinkSync(join(base,"node_modules"),join(root,"node_modules"),"junction")
  server = await createServer({
    root, configFile:false, plugins:[kvueSfc(),kotlinJs(),vue()],
    optimizeDeps:{include:["vue"]},
    server:{host:"127.0.0.1",port:0,fs:{allow:[root,base,realpathSync(join(base,"node_modules"))]}}
  })
  await server.listen()
  browser = await chromium.launch({channel:"chrome",headless:true})
  const page = await browser.newPage()
  page.on("pageerror",err=>errors.push(err.message))
  page.on("console",msg=>{ if (msg.type()==="error") errors.push(msg.text().slice(0,500)) })
  page.setDefaultTimeout(25000)
  await page.goto(server.resolvedUrls.local[0])
  await page.locator(".counter").first().click()
  await page.getByText("1 / 2",{exact:true}).waitFor()
  await page.waitForLoadState("networkidle")
  await page.evaluate(()=>window.__sfcPage=1)
  const file = join(root,"src/Counter.vue")
  const source = readFileSync(file,"utf8")
  const style = source.replace('class="counter"','data-test="updated" class="counter"')
  writeFileSync(file,style)
  await page.locator('[data-test="updated"]').first().waitFor()
  assert.deepEqual(await page.locator(".counter").allTextContents(),["1 / 2","Start"])
  writeFileSync(file,style.replace("ref(0)","ref(3)"))
  await page.getByText("3 / 6",{exact:true}).first().waitFor()
  writeFileSync(file,style.replace("ref(0)","ref(3)").replace('$count / $twice','$twice / $count'))
  await page.getByText("6 / 3",{exact:true}).first().waitFor()
  writeFileSync(file,style.replace("ref(0)","ref(3)").replace("</button>","{{ count + 1 }}</button>"))
  await page.getByText("3 / 6 4",{exact:true}).first().waitFor()
  assert.equal(await page.evaluate(()=>window.__sfcPage),1)
  assert.deepEqual(errors,[])
  console.log("PASS Kotlin SFC dev server, markup, Kotlin body and Kotlin expression edits")
} finally {
  await browser?.close()
  await server?.close()
  rmSync(root,{recursive:true,force:true})
}
