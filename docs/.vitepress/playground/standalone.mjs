// Optional, single-file DSL editor for offline demos. The site uses the
// same Vue components and iframe but loads K2 on demand over HTTP.
import { readFileSync as read, writeFileSync as write, mkdirSync } from 'node:fs'
import { resolve, join } from 'node:path'
import { build } from 'esbuild'
import { parse, compileScript } from 'vue/compiler-sfc'
import { names } from './layout.mjs'
import { browserNotices } from '../licenses.mjs'

const theme = resolve('.vitepress/theme')
const data = Object.fromEntries(names.map(name => [name, {
  source: read('examples/src/jsMain/kotlin/'+name+'.kt','utf8').trim()
}]))
const result = await build({
  stdin: {
    contents: "import {createApp} from 'vue'; import Play from './Playground.vue'; createApp(Play).mount('#root')",
    resolveDir: theme
  },
  write:false, bundle:true, format:'iife', target:'es2020', outdir:'out', minify:true,
  define: {
    __VUE_OPTIONS_API__:'true', __VUE_PROD_DEVTOOLS__:'false',
    __VUE_PROD_HYDRATION_MISMATCH_DETAILS__:'false', 'process.env.NODE_ENV':'"production"'
  },
  plugins:[{ name:'offline-playground', setup(builder) {
    builder.onLoad({filter:/\.vue$/}, ({path}) => {
      const { descriptor }=parse(read(path,'utf8'),{filename:path})
      const script=compileScript(descriptor,{id:descriptor.filename,inlineTemplate:true})
      return { contents:script.content, loader:'ts', resolveDir:theme }
    })
    builder.onLoad({filter:/demos\.data\.mts$/},()=>({contents:'export const data='+JSON.stringify(data)}))
    builder.onResolve({filter:/frame\.txt\?url$/},()=>({path:resolve('examples/build/playground/frame.txt')}))
    builder.onLoad({filter:/frame\.txt$/},({path})=>({contents:read(path,'utf8'), loader:'text'}))
    builder.onResolve({filter:/^vitepress$/},()=>({namespace:'stub',path:'vitepress'}))
    builder.onLoad({filter:/.*/,namespace:'stub'},()=>({contents:"export const withBase=()=> 'https://github.com/IceCream-QAQ/KVUE#readme'"}))
  }}]
})
const css=result.outputFiles.find(f=>f.path.endsWith('.css')).text
const js=result.outputFiles.find(f=>f.path.endsWith('.js')).text
const font=read('node_modules/@fontsource-variable/jetbrains-mono/files/jetbrains-mono-latin-wght-normal.woff2').toString('base64')
const notices=[read('../LICENSE','utf8'),read('../NOTICE','utf8'),browserNotices(true)]
  .join('\n\n').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;')
const html=`<!doctype html><html lang="zh-CN">
<meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline' blob:; frame-src 'self' about:; font-src data:; img-src data: blob:; connect-src 'none'; base-uri 'none'; form-action 'none'">
<title>KVUE · Playground</title>
<style>
@font-face{font-family:'JetBrains Mono Variable';src:url(data:font/woff2;base64,${font}) format('woff2');font-weight:100 800}
*{box-sizing:border-box}body,h1,p,pre,ul{margin:0}button,textarea,input{font:inherit;color:inherit;border:none;background:none;padding:0}button{cursor:pointer}input,button{line-height:1.6}button:disabled{cursor:default}body{font:16px/1.5 var(--vp-font-family-base);color:var(--vp-c-text-1);background:var(--vp-c-bg)}:root{--vp-c-bg:#fff;--vp-c-bg-soft:#f5f4fb;--vp-c-danger-1:#a42146;--vp-c-danger-soft:#fef1f6}a{color:inherit}
${read(join(theme,'style.css'),'utf8')}
${css}
</style>
<div id="root"></div><script>if(matchMedia('(prefers-color-scheme:dark)').matches)document.documentElement.classList.add('dark');${js.replace(/<\/script/gi,'<\\/script')}</script>
<details style="margin:16px"><summary>KVUE · Apache-2.0 与第三方许可</summary><pre style="white-space:pre-wrap;overflow-wrap:anywhere">${notices}</pre></details>
</html>`
mkdirSync('../build/playground-preview',{recursive:true})
write('../build/playground-preview/KVUE-Playground.html',html)
