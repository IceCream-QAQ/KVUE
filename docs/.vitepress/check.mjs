import { existsSync, readFileSync, readdirSync } from 'node:fs'
import { resolve, relative } from 'node:path'
import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('./dist/', import.meta.url))
const base = process.env.DOCS_BASE || '/'
const origin = 'https://docs.invalid'
const htmlFiles = readdirSync(root, { recursive: true }).filter(file =>
  file.endsWith('.html') && !file.startsWith('dokka') && file !== '404.html'
)
const pages = new Map(htmlFiles.map(file => [resolve(root, file), readFileSync(resolve(root, file), 'utf8')]))
let links = 0
for (const [file, html] of pages) {
  const name = relative(root, file).replaceAll('\\', '/')
  const here = new URL(base + name, origin)
  assert(!html.includes('<!--@include:'), 'Unresolved include in ' + name)
  assert(html.includes('<h1'), 'Empty page: ' + name)
  const english = name.startsWith('en/')
  assert(html.includes(`<html lang="${english ? 'en' : 'zh-CN'}"`), 'Wrong language in ' + name)
  if (name !== 'playground.html') {
    const path = name.replace(/^en\//, '').replace(/(^|\/)index\.html$/, '$1')
    const alternate = base + (english ? '' : 'en/') + path
    const languageLink = html.match(/<a\b[^>]*\bhreflang="[^"]+"[^>]*>/)?.[0]
    assert(languageLink?.includes(`href="${alternate}"`), name + ' should switch to ' + alternate)
  }
  if (english) {
    assert(html.includes(`href="${base}playground.html"`), 'Missing Chinese Playground link in ' + name)
  }
  assert(!html.includes('KVUE/blob/master/guide/'), 'Guide links must stay within the site: ' + name)
  for (const [, value] of html.matchAll(/<(?:a|link|img|script)\b[^>]*?\b(?:href|src)="([^"]+)"/g)) {
    const url = new URL(value, here)
    if (url.origin !== origin) continue
    const path = decodeURIComponent(url.pathname)
    assert(path.startsWith(base), name + ' escapes DOCS_BASE: ' + path)
    const target = resolve(root, path.slice(base.length) + (path.endsWith('/') ? 'index.html' : ''))
    assert(existsSync(target), name + ' has a broken link to ' + path)
    if (url.hash && pages.has(target)) {
      const id = decodeURIComponent(url.hash.slice(1))
      assert(pages.get(target).includes('id="' + id + '"'), name + ' has an invalid anchor: ' + value)
    }
    links++
  }
}

const playground = pages.get(resolve(root, 'playground.html'))
assert(playground?.includes('Kotlin 源码') && playground.includes('sample-Counter'), 'Missing Playground editor or initial result')
assert(playground.includes('Element Plus') && playground.includes('Scratch.kt'), 'Missing Element Plus or blank tab')
const controls = playground.match(/<input\b[^>]*name="pg-compiler"[^>]*>/g) ?? []
assert.equal(controls.length, 2, 'Playground must show both compiler options')
assert(controls[0].includes('value="js"') && controls[0].includes('checked'))
assert(controls[1].includes('value="k2"') && controls[1].includes('disabled'), 'K2 must wait for the local availability flag')
assert(playground.includes('使用 JavaScript 模拟编译') && playground.includes('使用 Kotlin K2 浏览器内编译'))
const text = file=>readFileSync(resolve(root,file),'utf8')
for (const lang of ['', 'en/']) {
  for (const page of ['start', 'kjs']) {
    const file = lang + 'guide/' + page + '.html'
    const panel = text(file).match(/<section class="kv-install"[^>]*>([\s\S]+?)<\/section>/)?.[1]
    assert(panel, 'Missing install commands in ' + file)
    const tabs = [...panel.matchAll(/role="tab"[^>]*>(\w+)<\/button>/g)].map(match => match[1])
    assert.deepEqual(tabs, ['npm', 'yarn', 'pnpm', 'bun'], file)
    const full = page === 'kjs'
    assert.equal(/<input type="checkbox"[^>]*\bchecked\b/.test(panel), full, file)
    const lines = [...panel.matchAll(/<code\b[^>]*>([^<]+)<\/code>/g)].map(match => match[1])
    assert.deepEqual(lines, tabs.flatMap(manager => {
      const add = manager === 'npm' ? 'npm install' : manager + ' add'
      return [
        add + (manager === 'bun' ? ' -d' : ' -D') + ' -E @evil-kt/kjs@0.0.7' +
          (full ? ' typescript@6.0.3 vite@8.4.4 @vitejs/plugin-vue@6.1.2' : ''),
        add + ' -E @icecreamqaq/kvue@0.0.3' + (full ? ' vue@3.5.44' : '')
      ]
    }), file)
  }
}
for (const page of ['index.html','guide/start.html','playground.html','LICENSE.html','THIRD-PARTY-NOTICES.html']) {
  const html = text(page)
  assert.ok(html.includes('原创文档 CC BY 4.0') && html.includes('代码 Apache-2.0') && html.includes('第三方许可'), page)
}
assert.equal(text('LICENSE-CC-BY-4.0.txt'),readFileSync(new URL('../LICENSE-CC-BY-4.0.txt',import.meta.url),'utf8'))
assert.equal(text('licenses/Apache-2.0.txt'),readFileSync(new URL('../../LICENSE',import.meta.url),'utf8'))
const notices=text('licenses/THIRD-PARTY-NOTICES.txt')
for (const credit of ['VitePress','JetBrains Mono Project','Inter Project Authors','Lucide Contributors',
    'Cole Bemis','Yuxi (Evan) You','Element Plus','SIL OPEN FONT LICENSE']) {
  assert.ok(notices.toLowerCase().includes(credit.toLowerCase()),credit)
}
const config=JSON.parse(text('playground-config.json'))
assert.equal(typeof config.k2,'boolean')
if (config.k2) {
  const compiler = resolve(root,'playground/js')
  const assets = JSON.parse(text('playground/js/kotlin-assets.json'))
  const manifest = JSON.parse(text('playground/js/libraries/kotlin-libraries.json'))
  assert.ok(manifest.modifiedBy.includes('KVUE'))
  for (const file of [...assets.compiler.parts,assets.stdlib.file,'kotlin-compiler-worker.js','kotlin-compiler-image.js']) {
    assert(existsSync(resolve(compiler,file)), 'Missing K2 asset ' + file)
  }
  for (const name of ['kvui','kvue-runtime','docs-examples']) {
    assert(existsSync(resolve(compiler,'libraries',manifest.libraries[name].file)), 'Missing Kotlin library ' + name)
  }
  for (const file of ['LICENSE','NOTICE','THIRD-PARTY-NOTICES.md','licenses/GraalVM-LICENSE.txt','licenses/GraalVM-NOTICE.txt',
    'licenses/GraalVM-license-information-user-manual.zip','toolchain.lock.json']) {
    assert.deepEqual(readFileSync(resolve(root,'playground',file)),readFileSync(new URL('../node_modules/@live-codes/kotlin-wasm/'+file,import.meta.url)),file)
  }
} else assert.ok(!existsSync(resolve(root,'playground')), 'Site-only build includes compiler assets')
assert(readdirSync(resolve(root,'assets')).some(n=>n.startsWith('frame.')&&n.endsWith('.txt')), 'Missing Playground runtime')
for (const name of ['Counter', 'Greeting', 'Cart', 'FilterList']) {
  const html = pages.get(resolve(root, 'examples.html'))
  assert(html.includes('sample-' + name), 'Missing interactive example ' + name)
}
for (const lang of ['', 'en/']) {
  for (const name of ['ide-and-build', 'vue-js-components']) {
    const page = lang + name + '.html'
    assert(pages.get(resolve(root, page)).includes('class="kv-flow"'), 'Missing diagram for ' + page)
  }
}
for (const name of ['kvui', 'kvue-runtime']) {
  assert(existsSync(resolve(root, 'dokka', name, 'index.html')), 'Missing generated API for ' + name)
}
console.log('Checked ' + pages.size + ' documentation pages, ' + links + ' local links and both Dokka modules.')
