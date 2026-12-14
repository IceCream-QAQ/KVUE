import { createApp, h, shallowRef, nextTick } from 'vue'
import * as components from 'element-plus'
import { playgroundHost } from '../../examples/build/compileSync/js/main/productionExecutable/kotlin/KVUE-docs-examples.mjs'
import { createSession } from './incremental.mjs'

export function start(port) {
  const compile=createSession()
  const program=shallowRef(null)
  let revision=0
  const app=createApp({render:()=>h(playgroundHost(),{key:revision,program:program.value})})
  let mounted=false, current=0, sample=''
  const fail=e=>port.postMessage({ id:current, error:String(e.message ?? e), offset:e.offset, k2:e.k2 })
  window.addEventListener('error',e=>fail(e.error ?? e.message))
  window.addEventListener('unhandledrejection',e=>fail(e.reason))
  app.config.errorHandler=fail
  port.onmessage=async({data})=>{
    if ('dark' in data) document.documentElement.classList.toggle('dark',data.dark)
    if (!data.id) return
    const {id,name,source,reset,module}=data
    current=id
    let mode
    try {
      if(module) {
        const url=URL.createObjectURL(new Blob([module],{type:'text/javascript'}))
        try { await import(url) } finally { URL.revokeObjectURL(url) }
        mode='K2'
      } else {
        const plan=compile(source,components,reset||name!==sample)
        sample=name
        if(!plan.reuse) revision++
        program.value=plan.program
        if (!mounted) {app.mount('#app'); mounted=true}
        mode=plan.reuse?'RenderFun 增量':'DSL 编译'
      }
      await nextTick()
      requestAnimationFrame(()=>requestAnimationFrame(()=>{
        if (current === id) port.postMessage({id,mode})
      }))
    } catch (e) { fail(e) }
  }
}
