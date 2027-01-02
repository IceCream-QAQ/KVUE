import assert from "node:assert/strict"
import {readFileSync} from "node:fs"
import {JSDOM} from "jsdom"

const errors = []
const report = console.error
console.error = (...args) => { errors.push(args); report(...args) }
const html = readFileSync("dist/index.html","utf8")
const entry = html.match(/src="\/(assets\/[^"]+\.js)"/)?.[1]
assert.ok(entry, html)
const dom = new JSDOM('<div id="app"></div>', {url:"http://localhost/"})
for (const key of ["window","document","Document","ShadowRoot","Node","Element","HTMLElement","SVGElement","MutationObserver","Event"])
  globalThis[key] = dom.window[key]
await import("./dist/" + entry)
const tick = () => new Promise(resolve => setTimeout(resolve,0))
const text = selector => [...document.querySelectorAll(selector)].map(node=>node.textContent.trim())
async function click(selector) {
  const el = document.querySelector(selector)
  assert.ok(el, document.body.innerHTML)
  el.click()
  await tick()
}

assert.deepEqual(text(".counter"), ["Start","Start"])
assert.ok(document.querySelector(".counter").getAttributeNames().some(name=>name.startsWith("data-v-")))
await click(".counter")
assert.deepEqual(text(".counter"), ["1 / 2","Start"])
assert.equal(document.querySelector(".counter").title,"Again")
assert.deepEqual(text("li"), ["1. KOTLIN","2. VUE"])
assert.deepEqual(text("output"), ["Choose a book"])
assert.equal(document.querySelector("#clear"),null)
const input = document.querySelector("input")
input.value = " vuE  "
input.dispatchEvent(new Event("input",{bubbles:true}))
await tick()
assert.deepEqual(text("li"), ["1. VUE"])
await click("li button")
assert.deepEqual(text("output"), ["Vue"])
await click("#clear")
assert.deepEqual(text("output"), ["Choose a book"])
assert.deepEqual(text("#toggle"), ["More"])
await click("#toggle")
assert.deepEqual(text("#toggle"), ["Less"])
document.querySelector("#app").__vue_app__.unmount()
assert.equal(document.querySelector("#app").innerHTML,"")
console.log("PASS Kotlin SFC instances, events, computed, bindings, v-if, typed loops and v-model")

const {render} = await import("./dist/ssr/ssr.js")
const serverHtml = await render()
assert.equal(await render(),serverHtml)
assert.match(serverHtml,/<h1>Kotlin \+ Vue<\/h1>/)
assert.equal((serverHtml.match(/>Start<\/button>/g) ?? []).length,2)
assert.match(serverHtml,/1\. KOTLIN/)
assert.match(serverHtml,/2\. VUE/)
assert.match(serverHtml,/>More<\/button>/)
assert.deepEqual(errors,[])
console.log("PASS Kotlin SFC SSR")
