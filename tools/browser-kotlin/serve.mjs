import { spawnSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { gzipSync } from 'node:zlib'
import { unzipSync } from 'fflate'

const here = dirname(fileURLToPath(import.meta.url))
const root = resolve(here, '../..')
const toolchain = join(here, 'node_modules/@live-codes/kotlin-wasm')
const assets = join(toolchain, 'assets/js')
const version = readFileSync(join(root, 'gradle/kvue.version'), 'utf8').trim()
const windows = process.platform === 'win32'
const tasks = [':kvue-runtime:jsJar', ':kvui:jsJar']
const build = spawnSync(windows ? 'cmd.exe' : './gradlew', windows ? ['/c', 'gradlew.bat', ...tasks] : tasks,
  { cwd: root, stdio: 'inherit' })
if (build.error) throw build.error
if (build.status !== 0) process.exit(build.status ?? 1)

// LiveCodes' JS back end accepts a packed directory of files, not the KLIB zip itself.
function packKlib(name) {
  const zip = readFileSync(join(root, name, 'build/libs', `${name}-js-${version}.klib`))
  const entries = Object.entries(unzipSync(zip)).filter(([file]) => !file.endsWith('/'))
  const count = Buffer.alloc(4)
  count.writeUInt32BE(entries.length)
  const data = [count]
  for (const [file, bytes] of entries) {
    const path = Buffer.from(file)
    const header = Buffer.alloc(2)
    header.writeUInt16BE(path.length)
    const size = Buffer.alloc(4)
    size.writeUInt32BE(bytes.length)
    data.push(header, path, size, bytes)
  }
  return Buffer.concat(data)
}

const manifest = JSON.parse(readFileSync(join(assets, 'libraries/kotlin-libraries.json'), 'utf8'))
const overlay = new Map()
for (const [name, pkg, dep] of [
  ['kvue-runtime', 'com.IceCreamQAQ.KVUE', 'kotlin-dom-api-compat'],
  ['kvui', 'com.IceCreamQAQ.KVUE.kvui', 'kvue-runtime']
]) {
  const raw = packKlib(name)
  const compressed = gzipSync(raw)
  const file = name + '.bin.gz'
  manifest.libraries[name] = {
    version, file, importRoots: [pkg], dependsOn: [dep],
    gzBytes: compressed.length, rawBytes: raw.length,
    rawSha256: createHash('sha256').update(raw).digest('hex')
  }
  overlay.set('/assets/js/libraries/' + file, compressed)
}
overlay.set('/assets/js/libraries/kotlin-libraries.json', Buffer.from(JSON.stringify(manifest)))

// The examples use manual component definitions and explicit update handlers in this lab.
// Only adapt these trusted starter files. Code edited by the reader is compiled verbatim.
const starters = {}
for (const name of ['Counter', 'Greeting', 'Cart', 'FilterList']) {
  const file = join(root, 'docs/examples/src/jsMain/kotlin', name + '.kt')
  starters[name] = readFileSync(file, 'utf8')
    .replace('package demo\n\n', 'import com.IceCreamQAQ.KVUE.ComponentDefinition\nimport com.IceCreamQAQ.KVUE.createApp\n')
    .replace('import com.IceCreamQAQ.KVUE.annotation.VueComponent\n',
      ['Greeting', 'FilterList'].includes(name) ? 'import com.IceCreamQAQ.KVUE.provided\n' : '')
    .replace('@VueComponent\n', '')
    .replace(/input\(vModel = (name|query), placeholder = (.*)\)/, (_, state, hint) =>
      `input(\n            placeholder = ${hint},\n            modelValue = provided(${state}),\n            onUpdateModelValue = { ${state} = it as String }\n        )`)
    .trim() + `\n\nfun main() {\n    val definition = ComponentDefinition("${name}", factory = { ${name}() })\n    createApp(definition).mount("#app")\n}\n`
}
overlay.set('/snippets.json', Buffer.from(JSON.stringify(starters)))

// Only the editor and static assets are served. No compile endpoint, project file access or uploads.
const server = createServer((req, res) => {
  const path = new URL(req.url, 'http://localhost').pathname
  if (req.method !== 'GET' || req.headers.host !== '127.0.0.1:' + server.address().port) {
    res.writeHead(403).end()
    return
  }
  let file
  if (path === '/') file = join(here, 'index.html')
  if (path === '/frame.html' || path === '/editor.js') file = join(here, path)
  if (path === '/vue.js') file = join(here, 'node_modules/vue/dist/vue.runtime.esm-browser.prod.js')
  if (/^\/src\/[\w.-]+\.js$/.test(path)) file = join(toolchain, path)
  if (/^\/assets\/js\/(libraries\/)?[\w.-]+$/.test(path)) {
    file = join(toolchain, path)
    // The compiler worker uses a data URL (opaque origin).
    if (req.headers.origin === 'null') res.setHeader('Access-Control-Allow-Origin', 'null')
  }
  const mime = file?.endsWith('.html') ? 'text/html' : path.endsWith('.js') ? 'text/javascript'
    : path.endsWith('.json') ? 'application/json' : 'application/octet-stream'
  try {
    const body = overlay.get(path) ?? (file && readFileSync(file))
    if (!body) return res.writeHead(404).end()
    res.setHeader('Content-Type', mime + (mime.startsWith('text/') ? '; charset=utf-8' : ''))
    res.setHeader('X-Content-Type-Options', 'nosniff')
    res.end(body)
  } catch { res.writeHead(404).end() }
})
server.listen(Number(process.env.PORT || 4177), '127.0.0.1', () => {
  console.log('KVUE browser compiler: http://127.0.0.1:' + server.address().port + '/')
})
