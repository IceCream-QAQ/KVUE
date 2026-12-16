// Build the catalog and the isolated runtime once. No lookup, install, or
// compilation endpoint is needed on the machine serving the site.
import { readFileSync as read, writeFileSync as write, mkdirSync, cpSync, rmSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { join } from 'node:path'
import { createHash } from 'node:crypto'
import { gzipSync } from 'node:zlib'
import { build } from 'esbuild'
import { unzipSync } from 'fflate'
import { siteLicenses } from '../licenses.mjs'

const root = fileURLToPath(new URL('../../', import.meta.url))
const work = join(root,'examples/build')
const out = join(work,'playground')
const publicDir = join(work,'public')
const assets = join(publicDir,'playground')
const siteOnly = process.argv.includes('--site-only')
const packages = join(root,'node_modules')
const kvue = 'com.IceCreamQAQ.KVUE'
const utf = file => read(file,'utf8')
const camel = name => name.split(/[-:]/).map(s=>s[0].toUpperCase()+s.slice(1)).join('')

// This module runs in the host editor. It is never installed as a user KLIB or loaded
// from the sandbox, and remains available in the single-file offline Playground.
async function prepareDiagnostics() {
  const dir = join(root,'../kvue-diagnostics-core/build/compileSync/js/main/productionExecutable/kotlin')
  await build({entryPoints:[join(dir,'KVUE-kvue-diagnostics-core.mjs')], bundle:true, minify:true,
    format:'esm', platform:'browser', outfile:join(out,'diagnostics.mjs')})
}

function generateCatalog() {
  const { components } = JSON.parse(utf(join(work,'generated/playground-elements/report.json')))
  const entries = {}
  for (const c of components) {
    const props = {key:'Any', className:'String', style:'String'}
    const wire = {className:'class'}
    const choices = {}, domains = {}, bindings = {}, required = []
    for (const prop of c.props) {
      props[prop.memberName] = prop.kotlin.replace(/\?$/, '')
      if (prop.memberName !== prop.name) wire[prop.memberName] = prop.name
      if (prop.required) required.push(prop.memberName)
      if (prop.domain?.length) domains[prop.memberName] = prop.domain
      const list = prop.domain?.filter(s => s.startsWith('=') && s.length>1).map(s=>s.slice(1))
      if (list?.length) choices[prop.memberName] = list
    }
    for (const event of c.events) {
      const key = 'on'+camel(event.name)
      props[key] = 'Callback'
      const actual = 'on'+event.name[0].toUpperCase()+event.name.slice(1)
      if (key !== actual) wire[key] = actual
      if (!event.name.startsWith('update:') || !event.arguments.length) continue
      const prop = c.props.find(p => 'on'+camel('update:'+p.name) === key)
      if (!prop) continue
      const alias = 'bind'+prop.memberName[0].toUpperCase()+prop.memberName.slice(1)
      const binding = {prop:prop.memberName, event:key, type:event.arguments[0], variadic:event.variadic}
      bindings[alias] = binding
      if (['modelValue','model-value'].includes(prop.name)) {
        bindings.vModel = binding
        props.vModel = props.bindModelValue = 'Binding'
      }
    }
    entries[c.name] = { component: c.exportName, props, wire, choices, domains, bindings, required, slots: c.slots, nullableModel: c.props.some(p=>p.name==='modelValue' && p.kotlin.endsWith('?')) }
  }
  const native = utf(join(root,'../kvui/src/main/kotlin/com/IceCreamQAQ/KVUE/kvui/Html.kt'))
  for (const [,name,params,body] of native.matchAll(/fun RenderGroup\.`?(\w+)`?\(([\s\S]*?)\n\): ElementNode \{([\s\S]*?)\n\}/g)) {
    const tag = body.match(/htmlElement\("([^"]+)"/)?.[1] ?? name
    if (['script','style','iframe','embed','object','base','link','meta','formaction'].includes(tag)) continue
    // Merge the String and RenderFun overloads into one tag. Text goes to
    // children, never to an HTML attribute or an Element Plus prop.
    const entry = entries[name] ??= {tag, props:{}, wire:{className:'class',tabIndex:'tabindex'}, bindings:{}}
    const {props,wire,bindings} = entry
    for (const [,key,type] of params.matchAll(/(?:^|\n)\s*(?:@VBind\([^\n]*?\)\s+)?`?(\w+)`?: ([^\n]+)/g)) {
      if (key === 'content') {
        if (type.startsWith('String,')) entry.textContent = true
        if (type.startsWith('RenderFun')) entry.blockContent = true
        continue
      }
      props[key] = /^on[A-Z]/.test(key) ? 'Callback' : type.split(/[?, =]/)[0]
    }
    for (const [,attr,key] of body.matchAll(/node\.property\("([\w-]+)", (\w+)\)/g)) if (attr!==key) wire[key]=attr
    if (['input','select','textarea'].includes(tag)) {
      props.vModel = props.bindModelValue = 'Binding'
      bindings.vModel = bindings.bindModelValue = {prop:'modelValue',event:'onUpdateModelValue',nativeDom:true,type:'Any?'}
    }
  }
  if (!entries.div?.textContent || !entries.div.blockContent || !entries.ElButton || !entries.ElInput) throw Error('Missing KVUI or Element Plus declarations')
  write(join(out,'catalog.mjs'), 'export default '+JSON.stringify(entries)+'\n')
  console.log('Playground components', components.length, 'KVUI tags', Object.keys(entries).length-components.length)
}

// Same length-prefixed KLIB directory format as tools/browser-kotlin.
function packKlib(path) {
  const files = Object.entries(unzipSync(read(path))).filter(([name])=>!name.endsWith('/'))
  const header = Buffer.alloc(4)
  header.writeUInt32BE(files.length)
  const data = [header]
  for (const [name, contents] of files) {
    const key = Buffer.from(name), k = Buffer.alloc(2), n = Buffer.alloc(4)
    k.writeUInt16BE(key.length)
    n.writeUInt32BE(contents.length)
    data.push(k,key,n,contents)
  }
  return Buffer.concat(data)
}

async function prepareCompiler() {
  const dist = join(assets,'js')
  const compiler = join(packages,'@live-codes/kotlin-wasm')
  cpSync(join(compiler,'assets/js'),dist,{recursive:true})
  for (const file of ['NOTICE','LICENSE','THIRD-PARTY-NOTICES.md','licenses','toolchain.lock.json']) cpSync(join(compiler,file),join(assets,file),{recursive:true})
  const index = join(dist,'libraries/kotlin-libraries.json')
  cpSync(index,join(assets,'upstream-kotlin-libraries.json'))
  cpSync(join(root,'../LICENSE'),join(assets,'licenses/KVUE-LICENSE.txt'))
  cpSync(join(root,'../NOTICE'),join(assets,'licenses/KVUE-NOTICE.txt'))
  cpSync(join(root,'licenses/GPL-2.0-with-Classpath-exception.txt'),join(assets,'licenses/GPL-2.0-with-Classpath-exception.txt'))
  const manifest = JSON.parse(utf(index))
  manifest.modifiedBy = 'KVUE added kvue-runtime, kvui and docs-examples. See ../../KVUE-NOTICE.txt.'
  const version = utf(join(root,'../gradle/kvue.version')).trim()
  for (const [name,base,importRoot,dep] of [
    ['kvue-runtime',join(root,'../kvue-runtime/build'),kvue,'kotlin-dom-api-compat'],
    ['kvui',join(root,'../kvui/build'),kvue+'.kvui','kvue-runtime'],
    ['docs-examples',work,'demo.elementplus','kvui']
  ]) {
    const contents = packKlib(join(base,'libs',name+'-js-'+version+'.klib'))
    const file = name+'.bin.gz', compressed = gzipSync(contents)
    manifest.libraries[name] = { version,file,importRoots:[importRoot],dependsOn:[dep],
      gzBytes:compressed.length,rawBytes:contents.length,rawSha256:createHash('sha256').update(contents).digest('hex') }
    write(join(dist,'libraries',file),compressed)
  }
  write(index,JSON.stringify(manifest))

  const locked = JSON.parse(utf(join(compiler,'toolchain.lock.json'))).javascript
  const upstream = JSON.parse(utf(join(compiler,'package.json'))).version
  const files = [locked.generatedHost, locked.wrapper, locked.manifest, ...locked.assets.compilerImage.gzParts]
  const hashes = files.map(({file,sha256}) => {
    const hash = createHash('sha256').update(read(join(dist,file))).digest('hex')
    if(hash !== sha256) throw Error('K2 asset hash mismatch: '+file)
    return hash+'  js/'+file
  })
  write(join(assets,'KVUE-NOTICE.txt'), `KVUE Playground · optional compiler package for KVUE ${version}

LiveCodes @live-codes/kotlin-wasm ${upstream}
https://github.com/live-codes/browser-kotlin/tree/main/packages/kotlin-wasm
Compiler host source: ${locked.host.repository}/tree/${locked.host.commit}
Build recipe and component hashes: toolchain.lock.json (javascript target)
Oracle open source portal: https://oss.oracle.com/sources/

The original LICENSE, NOTICE, THIRD-PARTY-NOTICES.md and licenses/ materials
are included. The Oracle GraalVM assets have separate terms. Review GFTC
and the loader's GPLv2 with Classpath exception before redistribution.
The upstream notice may describe a different compiler build. The checksums
below match the files actually shipped and the pinned toolchain lock.

KVUE modified js/libraries/kotlin-libraries.json to register kvue-runtime,
kvui and docs-examples. Its original is upstream-kotlin-libraries.json.
Those three additions use Apache-2.0. The compiler image, generated host,
worker and upstream library files are unchanged.

SHA-256
${hashes.join('\n')}
`)
}

async function prepareFrame() {
  const result = await build({absWorkingDir:root,entryPoints:['.vitepress/playground/frame.mjs'],bundle:true,
    format:'esm',minify:true,external:['vue','element-plus'],write:false})
  const plus = join(packages,'element-plus')
  const vue = join(packages,'vue')
  const script = utf(join(root,'.vitepress/playground/boot.js')).replace('/*MODULES*/[]', () => JSON.stringify([
    utf(join(vue,'dist/vue.runtime.esm-browser.prod.js')), utf(join(plus,'dist/index.full.min.mjs')), result.outputFiles[0].text
  ])).replace(/<\/script/gi,'<\\/script')
  const style = utf(join(plus,'dist/index.css'))+'\n'+utf(join(plus,'theme-chalk/dark/css-vars.css'))+'\n'+utf(join(root,'.vitepress/playground/frame.css'))
  write(join(out,'frame.txt'),`<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; img-src data: blob:; script-src 'unsafe-inline' blob:; connect-src 'none'; base-uri 'none'; form-action 'none'">
<style>${style}</style></head><body><div id="app"></div><script>${script}</script></body></html>`)
}

mkdirSync(out,{recursive:true})
// :prepareDocs owns this generated subtree. A full build followed by a
// site-only build must never leak an old compiler image into the site.
rmSync(assets,{force:true,recursive:true})
siteLicenses(publicDir)
write(join(publicDir,'playground-config.json'),JSON.stringify({k2:!siteOnly})+'\n')
generateCatalog()
await prepareDiagnostics()
if (!siteOnly) await prepareCompiler()
if (!process.argv.includes('--compiler-only')) await prepareFrame()
