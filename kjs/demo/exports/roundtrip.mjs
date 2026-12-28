// Only compiled downstream modules and the chosen Vue library reach Vite.
import assert from "node:assert/strict"
import {writeFileSync} from "node:fs"
import {resolve} from "node:path"
import {build,preview} from "vite"
import {chromium} from "playwright-core"

const [producer,consumer,entry,wrapper]=process.argv.slice(2)
const label=producer+" -> Vue -> "+consumer
writeFileSync("roundtrip.html",`<!doctype html><div id="app"></div><script type="module">
import {createApp} from "vue"
import {screen,mounted} from ${JSON.stringify(entry)}
const app=createApp(screen())
app.mount("#app")
window.ready=mounted
window.dispose=()=>app.unmount()
</script>`)
const outDir="dist-roundtrip"
await build({configFile:false,logLevel:"warn",resolve:{dedupe:["vue"],alias:{roundtrip:resolve(wrapper)}},
  build:{outDir,rollupOptions:{input:"roundtrip.html"}}})
const server=await preview({configFile:false,build:{outDir},preview:{host:"127.0.0.1",port:0}})
let browser
try {
  browser=await chromium.launch(process.env.CHROME_BIN?{executablePath:process.env.CHROME_BIN}:{channel:"chrome"})
  const page=await browser.newPage()
  page.setDefaultTimeout(10000)
  const errors=[]
  page.on("pageerror",e=>{errors.push(e.message);console.error(e.stack)})
  await page.goto(server.resolvedUrls.local[0]+"roundtrip.html")
  assert.deepEqual(errors,[],label)
  assert.equal(await page.evaluate(()=>window.ready()),true,label)
  assert.deepEqual(await page.locator(".item").allTextContents(),["Kotlin:0","Vue:1"],label)
  const text=id=>page.locator("#"+id).textContent()
  assert.equal(await text("model"),"Kotlin",label)
  await page.locator(".item").last().click()
  assert.equal(await text("model"),"Vue",label)
  assert.equal(await text("event"),"1/Vue",label)
  await page.click("#first")
  assert.equal(await text("initial"),"Kotlin",label)
  await page.click("#author")
  assert.equal(await text("event"),"1/Ada",label)
  await page.evaluate(()=>window.dispose())
  assert.equal(await page.evaluate(()=>window.ready()),false,label)
  assert.equal(await page.locator("#app").innerHTML(),"",label)
  assert.deepEqual(errors,[],label)
  console.log("PASS",label,"rows, models, item, choose, selected once, first, typed refs and unmount")
} finally {
  await browser?.close()
  server.httpServer.closeAllConnections()
  await server.close()
}
