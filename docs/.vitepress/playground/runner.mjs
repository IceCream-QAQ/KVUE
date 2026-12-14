import { createK2 } from './k2.mjs'
// Only trusted, prebundled code runs in the document. Compiled source runs
// in a sandbox with an opaque origin and a dedicated MessagePort.
export function createRunner(stage,frameSource,workerUrl,report,progress) {
  let port, ready, worker, pending, fullFrame = false, disposed = false, activeId
  let loading, html
  async function loadFrame() {
    if (frameSource.startsWith('<')) return frameSource
    const res=await fetch(frameSource)
    if (!res.ok) throw Error('预览资源加载失败，请刷新页面')
    return res.text()
  }
  const dark=()=>document.documentElement.classList.contains('dark')
  const theme=new MutationObserver(()=>port?.postMessage({dark:dark()}))
  theme.observe(document.documentElement,{attributes:true,attributeFilter:['class']})
  function connect(full) {
    port?.close()
    fullFrame=full
    const frame=document.createElement('iframe')
    frame.title='KVUE 运行结果'
    frame.sandbox='allow-scripts'
    frame.srcdoc=html
    ready=new Promise((resolve,reject)=>{
      const timer=setTimeout(()=>{ready=null;reject(Error('预览环境启动超时'))},25000)
      frame.addEventListener('load',()=>{
        if(disposed || stage.firstElementChild!==frame) return
        const channel=new MessageChannel()
        port=channel.port1
        port.onmessage=({data})=>{
          if(!data.id) {
            clearTimeout(timer)
            if(data.ready) resolve()
            else { ready=null; reject(Error(data.error)) }
            return
          }
          if (data.id!==activeId) return
          if(data.error) {
            const error=Object.assign(Error(String(data.error).slice(0,2400)),{offset:data.offset,k2:data.k2})
            if(pending) pending.reject(error)
            else report(error)
          } else pending?.resolve(data.mode)
          pending=null
        }
        frame.contentWindow.postMessage(null,'*',[channel.port2])
      },{once:true})
    })
    stage.replaceChildren(frame)
  }
  async function run(job) {
    activeId=job.id
    pending?.reject(Error('预览已替换'))
    pending=null
    if (!html) {
      try { html=await (loading ??= loadFrame()) } finally { loading=null }
    }
    if(disposed || activeId!==job.id) throw Error('预览已替换')
    if (!ready || fullFrame || job.module) connect(Boolean(job.module))
    await ready
    if(disposed || activeId!==job.id) throw Error('预览已替换')
    return new Promise((resolve,reject)=>{
      const timer=setTimeout(()=>{
        if(pending?.id===job.id) { pending=null; ready=null; reject(Error('组件挂载超时')) }
      },12000)
      pending={id:job.id,resolve:mode=>{clearTimeout(timer);resolve(mode)},reject:e=>{clearTimeout(timer);reject(e)}}
      port.postMessage({...job,dark:dark()})
    })
  }
  function stop() {
    worker?.stop()
    worker=null
  }
  function compile(code) {
    if(!workerUrl) throw Error('独立 HTML 仅提供 DSL 预览。请到文档站使用 K2 编译。')
    if (!worker || worker.failed) worker=createK2(workerUrl,progress)
    return worker.compile(code)
  }
  function dispose() {
    disposed=true
    stop()
    pending?.reject(Error('组件已卸载'))
    port?.close()
    theme.disconnect()
  }
  return {run,compile,stop,dispose}
}
