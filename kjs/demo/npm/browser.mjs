import assert from "node:assert/strict"
import {readFileSync,writeFileSync} from "node:fs"
import {createServer} from "vite"
import {chromium} from "playwright-core"

const server=await createServer({server:{host:"127.0.0.1",port:0}})
const file="src/Widgets.kt"
const source=readFileSync(file,"utf8")
const edited=source.replace("Clicks: ","Total: ")
let browser
try {
  await server.listen()
  browser=await chromium.launch(process.env.CHROME_BIN?{executablePath:process.env.CHROME_BIN}:{channel:"chrome"})
  const page=await browser.newPage()
  const errors=[]
  page.on("pageerror",e=>{ errors.push(e.message);console.error(e.message) })
  await page.goto(server.resolvedUrls.local[0],{timeout:90000})
  const start=await page.evaluate(()=>performance.timeOrigin)
  const input=page.locator("input"), action=page.locator("button")
  const label=text=>page.waitForFunction(label=>document.querySelector("button")?.textContent===label,text)
  await label("DEMOClicks: 0")
  assert.equal(await input.evaluate(e=>document.activeElement===e),true)
  await input.fill("Ada")
  await label("ADAClicks: 0")
  await action.click()
  await label("ADAClicks: 1")
  assert.equal(await input.inputValue(),"ADA")
  assert.notEqual(edited,source)
  writeFileSync(file,edited)
  await label("ADATotal: 1")
  await action.click()
  await label("ADATotal: 2")
  assert.equal(await page.evaluate(()=>performance.timeOrigin),start)
  assert.equal(await page.evaluate(()=>window.dispose()),true)
  assert.equal(await action.count(),0)
  assert.deepEqual(errors,[])
  console.log("PASS original identity, slot, focus, model, event, HMR and unmount")
} finally {
  try {
    await browser?.close()
    await server.close()
  } finally {
    if (readFileSync(file,"utf8")===edited) writeFileSync(file,source)
  }
}
