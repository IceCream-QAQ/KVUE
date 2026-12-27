// Run the production Gradle output as UMD in an actual browser, with the
// consumer's Vue. This consumer does not install the kjs CLI or Vite.
import assert from "node:assert/strict"
import {join} from "node:path"
import {pathToFileURL} from "node:url"
const {chromium}=await import(process.env.KJS_PLAYWRIGHT ? pathToFileURL(process.env.KJS_PLAYWRIGHT).href : "playwright-core")
const browser=await chromium.launch({channel:"chrome",headless:true})
try {
  const page=await browser.newPage()
  const errors=[]
  page.on("pageerror",error=>errors.push(error.message))
  await page.setContent('<main id="app"></main>')
  const base=import.meta.dirname
  const out=join(base,"build/js/packages/dual-kmp/kotlin")
  await page.addScriptTag({path:join(base,"node_modules/vue/dist/vue.global.prod.js")})
  await page.evaluate(()=>{globalThis.vue=Vue})
  for (const name of ["kotlin-kotlin-stdlib","KVUE-kvue-runtime","KVUE-kvui","dual-kmp"])
    await page.addScriptTag({path:join(out,name+".js")})
  assert.deepEqual(errors,[])
  const result=await page.evaluate(async()=>{
    const {createApp,ref,isRef,nextTick}=Vue
    const {pickerProbe,refProbe}=globalThis["dual-kmp"].dual
    const model=ref("first")
    const events=[]
    const app=createApp({render:()=>pickerProbe(model.value,title=>{
      events.push(title)
      model.value="selected"
    })})
    app.mount("#app")
    const button=()=>document.querySelector("[data-probe]")
    const text=()=>button().textContent
    const before=text()
    button().click()
    await nextTick()
    const after=text()
    model.value="updated"
    await nextTick()
    const updated=text()
    app.unmount()
    const probe=refProbe()
    const boxed=probe.handle!==probe.raw && !isRef(probe.handle) && isRef(probe.raw)
    probe.write(7)
    probe.stop()
    probe.raw.value=9
    return {before,after,updated,events,boxed,history:probe.history,empty:!document.querySelector("#app").hasChildNodes()}
  })
  assert.deepEqual(result,{before:"first:0",after:"selected:0",updated:"updated:0",events:["first"],boxed:true,history:[2,7],empty:true})
  assert.deepEqual(errors,[])
  console.log("KMP Chrome verified JS object rows, slots, two-way updates, boxed ref and cleanup")
} finally {
  await browser.close()
}
