import assert from "node:assert/strict"
import { existsSync, readFileSync } from "node:fs"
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

const kmp = process.argv.includes("--kmp")
if (kmp) {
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
// The exact same exported component lives in each independent consumer.
const {pickerProbe,panelProbe}=kmp ?
  (await import("./build/js/packages/dual-kmp/kotlin/dual-kmp.js")).default.dual :
  await import("./.kjs/current/kotlin_shelf/dual/PickerProbe.export.mjs")
const {createApp,ref,nextTick}=await import("vue")
const panelTitle=ref("Form")
const mode=ref(0)
const trace=[]
let actions
const panel=createApp({render:()=>{
  const vnode=panelProbe(panelTitle.value,mode.value,name=>trace.push(name))
  actions=Object.hasOwn(vnode.children,"actions")
  return vnode
}})
panel.mount("#app")
assert.equal(actions,false)
assert.equal(text("#app"),"FormFallbackEnd")
assert.deepEqual(trace.splice(0),["form","footer"])
mode.value=1
await nextTick()
assert.equal(actions,true)
assert.equal(text("#app"),"FormFallbackEnd")
assert.deepEqual(trace.splice(0),["form","empty","footer"])
mode.value=2
panelTitle.value="Edit"
await nextTick()
assert.equal(text("#app"),"EditSaveEnd")
assert.deepEqual(trace.splice(0),["form","actions","footer"])
panel.unmount()
console.log("PASS shared form, conditional named slots, fallback and execution order")
const model=ref("first")
const events=[]
const fixture=createApp({render:()=>pickerProbe(model.value,title=>{
  events.push(title)
  model.value="selected"
})})
fixture.mount("#app")
assert.equal(text("[data-probe]"),"first:0")
await click("[data-probe]")
assert.deepEqual(events,["first"])
assert.equal(text("[data-probe]"),"selected:0")
model.value="updated"
await nextTick()
assert.equal(text("[data-probe]"),"updated:0")
fixture.unmount()
assert.equal(text("#app"),"")
dom.window.close()

// These checks use Vue's own API, without KVUE's isRef adapter.
const {isRef, reactive, shallowReactive, toRaw, isShallow, watch} = await import("vue")
const {refProbe} = kmp ?
  (await import("./build/js/packages/dual-kmp/kotlin/dual-kmp.js")).default.dual :
  await import("./.kjs/current/kotlin_shelf/dual/RefProbe.export.mjs")
const probe = refProbe()
if (!kmp) {
  const {nativeRows,existing,rawCount,singleProperty,fieldReferences,shallowProperty} =
      await import("./.kjs/current/kotlin_shelf/dual/NativeRows.export.mjs")
  assert.ok(isRef(rawCount()) && isRef(singleProperty()) && isRef(fieldReferences().pages))
  assert.equal(shallowProperty(),7)
  const property = singleProperty()
  const changes = []
  const stop = watch(property, value => changes.push(value), {flush:"sync"})
  property.value = 11
  stop()
  assert.deepEqual(changes,[11])
  const ref=nativeRows()
  assert.equal(isRef(ref),true)
  assert.equal(ref.value,2)
  assert.equal(existing().value,1)
  const runtime = "./.kjs/current/KVUE-kvue-runtime/com/IceCreamQAQ/KVUE/"
  assert.ok(!existsSync(runtime+"reactive/RefValue.mjs"), "Unexpected JS wrapper module")
  assert.doesNotMatch(readFileSync(runtime+"Reactivity.mjs","utf8"),/RefValue/)
}
const {isReadonly} = await import("vue")
assert.equal(probe.locked===probe.nativeLocked,!kmp)
assert.equal(isRef(probe.locked),!kmp)
assert.equal(isReadonly(probe.nativeLocked),true)
assert.equal(probe.reads(),1)
assert.equal(probe.readOnlyValue(),3)
assert.equal(probe.nativeLocked.value,3)
assert.equal(probe.reads(),2)
assert.equal(probe.writes(),0)
if (!kmp) {
  const dts = readFileSync("./.kjs/current/kotlin_shelf/dual/RefProbe.export.d.mts","utf8")
  assert.match(dts,/readonlyNumber\(\): Readonly<import\("vue"\)\.Ref<number>>/)
}
const {handle,raw,history} = probe
assert.equal(probe.member,4)
assert.equal(isRef(raw),true)
assert.equal(handle === raw,!kmp)
assert.equal(isRef(handle),!kmp)
assert.equal(handle.__v_skip === true,kmp)
assert.deepEqual(history,[2])
const nativeHistory = []
const stop = watch(kmp ? raw : handle, n => nativeHistory.push(n), {flush:"sync"})
probe.write(3)
assert.equal(raw.value,3)
assert.equal(probe.double(),6)
const state = reactive({count:handle, list:[handle]})
assert.equal(shallowReactive({count:handle}).count,handle)
assert.equal(state.list[0],handle)
if (kmp) {
  assert.equal(state.count,handle)
  state.count=4
  assert.equal(probe.read(),3)
  raw.value=4
} else {
  assert.equal(handle.value,3)
  assert.equal(state.count,3)
  state.count=4
  assert.equal(toRaw(state).count,handle)
  assert.equal(isShallow(probe.shallow),true)
  assert.equal(probe.computed.value,8)
  probe.computed.value=10
  assert.equal(probe.read(),5)
  handle.value=4
}
assert.equal(probe.read(),4)
assert.equal(probe.double(),8)
assert.deepEqual(history,kmp?[2,3,4]:[2,3,4,5,4])
assert.deepEqual(nativeHistory,history.slice(1))
stop()
probe.stop()
raw.value=8
assert.equal(probe.read(),8)
assert.equal(history.at(-1),4)
assert.equal(nativeHistory.at(-1),4)
assert.equal(probe.writes(),kmp?0:1)
probe.setDouble(20)
assert.equal(raw.value,10)
assert.equal(probe.readOnlyValue(),11)
assert.equal(probe.reads(),3)
assert.equal(probe.writes(),kmp?1:2)
console.log(kmp ? "KMP kept RefValue and markRaw" : "kjs passed the native Vue ref unchanged", "delegates, generic storage, reactive write-back and watch verified")

// Compare Kotlin control and direct JS invocation of the native stop handle.
const {watchProbe}=kmp ?
  (await import("./build/js/packages/dual-kmp/kotlin/dual-kmp.js")).default.dual :
  await import("./.kjs/current/kotlin_shelf/dual/WatchProbe.export.mjs")
const subject=watchProbe()
assert.equal(typeof subject.handle,kmp?"object":"function")
const controlSource=ref(null)
const controlEvents=[]
const controlStop=watch(controlSource,(value,old,cleanup)=>{
  controlEvents.push([old===undefined,value,old??null])
  cleanup(()=>controlEvents.push(["cleanup",value]))
},{immediate:true,flush:"sync"})
function assign(n){
  controlSource.value=n
  subject.write(n)
  assert.deepEqual(subject.events,controlEvents)
}
assign(1)
controlStop.pause()
if(kmp)subject.pause()
else subject.handle.pause()
assign(2)
assign(3)
controlStop.resume()
subject.resume()
assert.deepEqual(subject.events,controlEvents)
controlStop()
if(kmp)subject.dispose()
else subject.handle()
subject.stop()
assign(4)
assert.deepEqual(subject.events,[
  [true,null,null],["cleanup",null],[false,1,null],["cleanup",1],
  [false,3,1],["cleanup",3]
])
console.log("Vue watch identity, pause/resume, nullable history and cleanup verified")

// Keep the explicit undefined -> null adapter even when both runtimes have
// identical effect lifetimes. Compare each operation with the installed Vue.
const {scopeProbe}=kmp ?
  (await import("./build/js/packages/dual-kmp/kotlin/dual-kmp.js")).default.dual :
  await import("./.kjs/current/kotlin_shelf/dual/ScopeProbe.export.mjs")
const {effectScope,onScopeDispose,getCurrentScope}=await import("vue")
const scope=effectScope()
const changes=ref(0)
const log=[]
const result=scope.run(()=>{
  onScopeDispose(()=>log.push("outer"))
  effectScope().run(()=>{
    onScopeDispose(()=>log.push("child"))
    watch(changes,n=>log.push(n),{flush:"sync"})
  })
  return 17
})
const failure=Error("scope")
assert.throws(()=>scope.run(()=>{throw failure}),error=>error===failure)
assert.equal(getCurrentScope(),undefined)
assert.equal(scope.run(()=>undefined),undefined)
assert.equal(scope.run(()=>null),null)
changes.value++
scope.pause()
changes.value++
changes.value++
scope.resume()
scope.stop()
scope.stop()
changes.value++
assert.deepEqual(log,[1,3,"outer","child"])
assert.deepEqual(scopeProbe(),{value:result,active:false,missing:null,empty:null,sameError:true,events:log})
console.log("Nested EffectScope lifecycle matches Vue and Kotlin retains null for undefined")
