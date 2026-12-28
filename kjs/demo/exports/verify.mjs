// Run from an isolated Vue consumer with widgets.mjs and widgets.d.mts.
import assert from "node:assert/strict"
import {writeFileSync} from "node:fs"
import {spawnSync} from "node:child_process"
import {createRequire} from "node:module"
import {build,preview} from "vite"
import vue from "@vitejs/plugin-vue"
import {chromium} from "playwright-core"
import {createSSRApp,h} from "vue"
import {renderToString} from "vue/server-renderer"
import {RowPickerComponent as Picker} from "./widgets.mjs"

const require=createRequire(import.meta.url)
const vueTsc=process.env.VUE_TSC || require.resolve("vue-tsc")
const compilerOptions={strict:true,noEmit:true,skipLibCheck:true,target:"ES2022",module:"ESNext",moduleResolution:"bundler",types:[]}
const project="tsconfig.consumer.json"
function check(files) {
  writeFileSync(project,JSON.stringify({compilerOptions,vueCompilerOptions:{strictTemplates:true},files}))
  const result=spawnSync(process.execPath,["-e",
    'require(process.argv[1]).run(require.resolve("typescript/lib/tsc.js"))',vueTsc,"-p",project,"--pretty","false"],
    {encoding:"utf8"})
  const output=result.stdout+result.stderr
  if (files.includes("Negative.vue")) {
    assert.notEqual(result.status,0)
    for(const [file,lines] of [["Negative",[6,7,8,9,11]],["Control",[12,13,14,15,17]]]) {
      for(const line of lines) assert.ok(output.includes(file+".vue("+line+","),output)
    }
    assert.equal(output.match(/error TS/g)?.length,10,output)
  } else assert.equal(result.status,0,output)
}
check(["check.mts","Consumer.vue"])
check(["Negative.vue","Control.vue"])
const other=await import("./widgets.mjs")
assert.equal(Picker,other.RowPickerComponent)
if(other.pickerDefinition) assert.equal(other.pickerDefinition(),Picker)
const html=await renderToString(createSSRApp({render:()=>h(Picker,{rows:[{title:"SSR"}]},{
  item:({row,index,choose})=>h("b",row.title+index+typeof choose)
})}))
assert.match(html,/<b>SSR0function<\/b>/)
console.log("PASS strict Vue templates, generic JS contract, identity and SSR")

writeFileSync("consumer.html",`<!doctype html><div id="app"></div>
<script type="module">
import {createApp} from "vue"
import Consumer from "./Consumer.vue"
window.vm=createApp(Consumer)
window.vm.mount("#app")
</script>`)
const outDir="dist-consumer"
await build({configFile:false,plugins:[vue()],logLevel:"warn",build:{outDir,rollupOptions:{input:"consumer.html"}}})
const server=await preview({configFile:false,build:{outDir},preview:{host:"127.0.0.1",port:0}})
let browser
try {
  browser=await chromium.launch(process.env.CHROME_BIN?{executablePath:process.env.CHROME_BIN}:{channel:"chrome"})
  const page=await browser.newPage()
  const errors=[]
  page.on("pageerror",e=>errors.push(e.message))
  page.setDefaultTimeout(8000)
  await page.goto(server.resolvedUrls.local[0]+"consumer.html")
  assert.deepEqual(errors,[])
  assert.deepEqual(await page.locator(".row").allTextContents(),["0:Kotlin","1:Vue"])
  assert.equal(await page.locator("#author").textContent(),"Ada")
  await page.locator(".row").nth(1).click()
  assert.equal(await page.locator("#chosen").textContent(),"Vue")
  await page.click("#first")
  assert.equal(await page.locator("#initial").textContent(),"Kotlin")
  await page.evaluate(()=>window.vm.unmount())
  assert.equal(await page.locator("#app").innerHTML(),"")
  assert.deepEqual(errors,[])
  console.log("PASS Vue SFC, two row types, scoped slot, choose, selected, first and unmount")
} finally {
  await browser?.close()
  server.httpServer.closeAllConnections()
  await server.close()
}
