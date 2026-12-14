// Speak the packaged same-origin worker protocol. The compiler image is
// streamed as WASM and never converted to a 100 MB data URL on the main page.
export function createK2(base, progress) {
  const url = file => new URL(file, new URL(base, document.baseURI))
  const worker = new Worker(url('kotlin-compiler-worker.js'), {name:'kvue-k2'})
  const abort = new AbortController()
  const loaded = new Set()
  let requestId=0, pending, failure, manifest
  function fail(err) {
    failure=err
    pending?.reject(err)
    pending=null
    worker.terminate()
    abort.abort()
  }
  worker.onerror=e=>fail(Error(e.message||'无法加载 Kotlin 编译器'))
  worker.onmessageerror=()=>fail(Error('编译器响应无法解析'))
  worker.onmessage=({data})=>{
    if(data.type==='asset-error') { fail(Error(data.message)); return }
    if(data.type==='asset-progress') {
      if(data.file==='compiler' && data.total) progress('加载 K2 '+ Math.round(100*data.loaded/data.total)+'%')
      if(data.file==='stdlib') progress('加载 Kotlin 标准库…')
      return
    }
    if (!pending || data.id!==pending.id) return
    let result
    try { result=JSON.parse(data.answer) }
    catch { fail(Error('无法识别 K2 输出'));return }
    if(result.error) pending.reject(Error(result.error))
    else pending.resolve(result)
    pending=null
  }
  function request(operation,text,argument='') {
    if(failure) throw failure
    const id=++requestId
    return new Promise((resolve,reject)=>{
      pending={id,resolve,reject}
      worker.postMessage({id,operation,text,argument})
    })
  }
  async function get(file) {
    const response=await fetch(url('libraries/'+file),{signal:abort.signal})
    if(!response.ok) throw Error('无法加载 '+file)
    return response
  }
  async function install(name) {
    if(loaded.has(name)) return
    const lib=manifest.libraries[name]
    if(!lib) throw Error('找不到 Kotlin 库 '+name)
    for(const dep of lib.dependsOn) await install(dep)
    const raw=await (await get(lib.file)).blob()
    const head=new Uint8Array(await raw.slice(0,2).arrayBuffer())
    const blob=head[0]===31 && head[1]===139 ?
      await new Response(raw.stream().pipeThrough(new DecompressionStream('gzip'))).blob() : raw
    const payload=await new Promise((resolve,reject)=>{
      const reader=new FileReader()
      reader.onload=()=>resolve(reader.result.split(',')[1])
      reader.onerror=()=>reject(reader.error)
      reader.readAsDataURL(blob)
    })
    await request('addLibraries',payload,name)
    loaded.add(name)
  }
  async function compile(source) {
    const timeout=setTimeout(()=>fail(Error('Kotlin 编译超时')),180000)
    try {
      manifest ??= await (await get('kotlin-libraries.json')).json()
      await install('docs-examples')
      for(const [key,lib] of Object.entries(manifest.libraries)) {
        if(lib.importRoots.some(pkg=>source.includes('import '+pkg+'.'))) await install(key)
      }
      progress('K2 编译中…')
      const result=await request('compile',source)
      if (!result.ok) {
        const lines=(result.diagnostics??[]).filter(d=>d.severity==='ERROR').map(d=>{
          const text=source.slice(0,d.from)
          return 'Main.kt:'+text.split('\n').length+':'+(text.length-text.lastIndexOf('\n'))+': '+d.message
        })
        throw Error(lines.join('\n') || 'Kotlin 编译失败')
      }
      const main=result.files?.find(f=>f.name.endsWith('.mjs'))
      if(!main) throw Error('没有生成 JavaScript 模块')
      return new TextDecoder().decode(Uint8Array.from(atob(main.content),c=>c.charCodeAt(0)))
    } finally { clearTimeout(timeout) }
  }
  return {compile, get failed(){return Boolean(failure)}, stop:()=>fail(Error('已取消编译'))}
}
