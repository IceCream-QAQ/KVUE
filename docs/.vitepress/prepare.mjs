import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../../', import.meta.url))
const win = process.platform === 'win32'
const args = [
  '--max-workers=2', '--console=plain',
  '-Pkvue.docs=true', '-PkvueCentral=true', '-Pkvue.exposeGeneratedSources=true',
  ':docs-examples:prepareDocs'
]
const result = spawnSync(win ? 'cmd.exe' : './gradlew', win ? ['/c', 'gradlew.bat', ...args] : args,
  { cwd: root, stdio: 'inherit' })
if (result.error) throw result.error
if (result.status !== 0) process.exit(result.status ?? 1)
await import('./playground/generate.mjs')
