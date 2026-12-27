import assert from "node:assert/strict"
import { readFileSync } from "node:fs"
import { JSDOM } from "jsdom"

const dom = new JSDOM('<main id="app"></main>',{url:"http://localhost/"})
for (const key of ["window","document","Node","Element","HTMLElement","SVGElement","MutationObserver","Event","MouseEvent"])
  globalThis[key] = dom.window[key]
globalThis.ResizeObserver = dom.window.ResizeObserver = class { observe() {} unobserve() {} disconnect() {} }
globalThis.getComputedStyle=dom.window.getComputedStyle.bind(dom.window)
globalThis.requestAnimationFrame = dom.window.requestAnimationFrame = fn => setTimeout(fn,0)
globalThis.cancelAnimationFrame = dom.window.cancelAnimationFrame = clearTimeout
const text = selector => document.querySelector(selector)?.textContent
const tick = () => new Promise(done=>setTimeout(done,0))
async function click(selector) {
  const node = document.querySelector(selector)
  assert.ok(node, document.body.innerHTML)
  node.click()
  await tick()
}

if (process.argv.includes("--kmp")) {
  await import("./build/js/packages/dual-kmp/kotlin/dual-kmp.js")
  const {createApp} = await import("vue")
  const vm = createApp({render:globalThis.dualRows})
  vm.mount("#app")
  assert.equal(text("[data-pick]"),"Shared:0")
  await click("[data-pick]")
  assert.equal(globalThis.chosen,"Shared")
  vm.unmount()
  assert.equal(text("#app"),"")
  console.log("KMP mount, scoped slot, event and unmount OK")
} else {
  const html = readFileSync(new URL("dist/index.html",import.meta.url),"utf8")
  const entry = html.match(/src="\/(assets\/[^"]+\.js)"/)?.[1]
  assert.ok(entry,html)
  await import("./dist/"+entry)
  await tick()
  assert.equal(text("#state"),"Kotlin:13:ready")
  assert.equal(text("[data-row='1']"),"Vue/28/Kotlin")
  assert.equal(text(".grid span"),"count:2")
  await click("[data-pick='1']")
  assert.equal(text("#state"),"Kotlin:13:Vue")
  await click("[data-row='1']")
  assert.equal(text("#state"),"Vue:29:Vue")
  assert.equal(text(".el-table [data-cell='0']"),"K-001")
  await click("#append")
  assert.equal(text(".el-table [data-cell='1']"),"K-002")
  await click("[data-cell='1']")
  assert.equal(text("#state"),"Vue:29:K-002")
  await click(".grid:last-child button")
  assert.equal(text("#state"),"Vue:29:Ada")
  document.querySelector("#app").__vue_app__.unmount()
  assert.equal(text("#app"),"")
  console.log("kjs mount, KVUE + SFC slots, v-model, callbacks, refs and unmount OK")
}
dom.window.close()
