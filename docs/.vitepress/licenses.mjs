import { readFileSync, writeFileSync, readdirSync, mkdirSync, copyFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const docs = fileURLToPath(new URL('../', import.meta.url))
const read = path => readFileSync(join(docs, path), 'utf8')

// Include the runtime libraries and the packages bundled into the prebuilt
// Vue and Element Plus distributions. Do not traverse the whole build toolchain.
const shared = [
  'vue', '@vue/runtime-core', '@vue/runtime-dom', '@vue/reactivity', '@vue/shared',
  'element-plus', '@element-plus/icons-vue', '@ctrl/tinycolor', '@floating-ui/dom',
  '@floating-ui/core', '@floating-ui/utils', '@popperjs/core', '@vueuse/core', '@vueuse/shared',
  'async-validator', 'dayjs', 'lodash', 'lodash-es', 'memoize-one', 'normalize-wheel-es',
  'lucide-vue-next', '@fontsource-variable/jetbrains-mono',
]
const siteOnly = ['vitepress', 'minisearch', 'mark.js', 'focus-trap', 'tabbable', 'shiki']

export function browserNotices(standalone = false) {
  const texts = new Map()
  for (const name of standalone ? shared : [...shared, ...siteOnly]) {
    const path = join('node_modules', name)
    const pkg = JSON.parse(read(join(path, 'package.json')))
    const license = readdirSync(join(docs, path)).find(f => /^licen[cs]e(\.(txt|md))?$/i.test(f))
    if (!license) throw Error('Missing license for ' + name)
    const text = read(join(path, license))
    if (!texts.has(text)) texts.set(text, [])
    texts.get(text).push(pkg.name+'@'+pkg.version)
  }
  if (!standalone) texts.set(read('licenses/Inter-OFL.txt'), ['Inter'])
  const entries = [...texts].map(([text, packages]) => packages.join(', ')+'\n\n'+text)
  return [
    'KVUE · Browser distribution\n\n'+read('../THIRD-PARTY-NOTICES.md'),
    'Kotlin/JS runtime · JetBrains and contributors · Apache-2.0\nhttps://github.com/JetBrains/kotlin/blob/master/license/README.md',
    ...entries,
  ].join('\n\n========================================\n\n')
}

export function siteLicenses(publicDir) {
  const dir = join(publicDir,'licenses')
  mkdirSync(dir,{recursive:true})
  copyFileSync(join(docs,'../LICENSE'),join(dir,'Apache-2.0.txt'))
  copyFileSync(join(docs,'../NOTICE'),join(dir,'NOTICE.txt'))
  copyFileSync(join(docs,'LICENSE-CC-BY-4.0.txt'),join(publicDir,'LICENSE-CC-BY-4.0.txt'))
  writeFileSync(join(dir,'THIRD-PARTY-NOTICES.txt'),browserNotices())
}
