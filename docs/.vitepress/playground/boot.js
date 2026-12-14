// Runs inside an opaque-origin srcdoc. Install the import map before any
// module is evaluated, so Kotlin, KVUE and Element Plus share one Vue.
(() => {
  const [vue,plus,entry] = /*MODULES*/[]
  const url = code=>URL.createObjectURL(new Blob([code],{ type:'text/javascript' }))
  const map=document.createElement('script')
  map.type='importmap'
  map.textContent=JSON.stringify({imports:{vue:url(vue),'element-plus':url(plus)}})
  document.head.append(map)
  window.addEventListener('message',async e=>{
    if(e.source!==parent || !e.ports[0]) return
    const port=e.ports[0]
    try {
      const { start }=await import(url(entry))
      start(port)
      port.postMessage({ready:true})
    } catch(error) { port.postMessage({error:String(error)}) }
  },{once:true})
})()
