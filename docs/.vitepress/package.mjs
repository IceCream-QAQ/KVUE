// The site archive never contains K2. Extracting the optional package last
// enables the worker by replacing only playground-config.json.
import { readFileSync, writeFileSync, mkdirSync, readdirSync } from 'node:fs'
import { join, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'
import { zipSync, strToU8 } from 'fflate'
import assert from 'node:assert/strict'

const docs = fileURLToPath(new URL('../',import.meta.url))
const output = resolve(docs,'../build/distributions')
const compilerOnly = process.argv.includes('--compiler-only')
const root = join(docs,compilerOnly ? 'examples/build/public' : '.vitepress/dist')
const flag = 'playground-config.json'
const enabled = JSON.parse(readFileSync(join(root,flag),'utf8')).k2
assert.equal(enabled,!process.argv.includes('--site-only'))
const site = {}, compiler = {}
for (const file of readdirSync(root,{recursive:true,withFileTypes:true})) {
  if (!file.isFile()) continue
  const path = join(file.parentPath,file.name)
  const relative = path.slice(root.length+1).split(sep).join('/')
  const k2 = relative.startsWith('playground/')
  if (relative===flag || (compilerOnly && !k2)) continue
  const group = k2 ? compiler : site
  const packed = /\.(?:gz(?:\.\d+)?|zip|woff2?)$/.test(relative)
  group[relative]=[readFileSync(path),{level:packed ? 0 : 6}]
}
mkdirSync(output,{recursive:true})
function save(name,files,k2) {
  files[flag]=strToU8(JSON.stringify({k2})+'\n')
  const target=join(output,name+'.zip')
  writeFileSync(target,zipSync(files))
  console.log('Packaged',target)
}
if (!compilerOnly) {
  for (const file of ['index.html','playground.html','LICENSE.html','THIRD-PARTY-NOTICES.html',
    'LICENSE-CC-BY-4.0.txt','licenses/Apache-2.0.txt','licenses/THIRD-PARTY-NOTICES.txt']) assert.ok(site[file],file)
  assert.ok(!Object.keys(site).some(file=>/\.wasm(?:\.|$)|kotlin-compiler|GraalVM/.test(file)))
  save('kvue-docs',site,false)
}
if (enabled) {
  for (const file of ['LICENSE','NOTICE','THIRD-PARTY-NOTICES.md','KVUE-NOTICE.txt','toolchain.lock.json',
    'licenses/GraalVM-LICENSE.txt','licenses/GPL-2.0-with-Classpath-exception.txt','js/kotlin-compiler-worker.js']) {
    assert.ok(compiler['playground/'+file],file)
  }
  save('kvue-playground-compiler',compiler,true)
} else assert.deepEqual(compiler,{})
