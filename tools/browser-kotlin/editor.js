import { createCompiler } from '/src/index.js'

const source = document.querySelector('#source')
const sample = document.querySelector('#sample')
const status = document.querySelector('#status')
const target = document.querySelector('#target')
const run = document.querySelector('#run')
const reset = document.querySelector('#reset')
const examples = await (await fetch('/snippets.json')).json()
const vue = await (await fetch('/vue.js')).text()
for (const name of Object.keys(examples)) sample.add(new Option(name + '.kt', name))
let compiler
let output
const report = (text, error = false) => {
  status.textContent = text
  status.classList.toggle('error', error)
}
function restore() {
  source.value = examples[sample.value]
  target.replaceChildren()
  report('点击“编译运行”查看效果。')
}
sample.onchange = reset.onclick = restore
source.onkeydown = e => {
  if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
    e.preventDefault()
    run.click()
  }
}
run.onclick = async () => {
  const code = source.value
  reset.disabled = sample.disabled = run.disabled = true
  target.replaceChildren()
  try {
    if (!compiler) {
      report('正在准备 K2/Wasm…')
      compiler = await createCompiler({
        target: 'js', baseUrl: new URL('/assets/', location.href),
        onProgress: p => report('加载编译器 ' + Math.round(p * 100) + '%')
      })
    }
    report('正在编译…')
    const result = await compiler.compile(code, { timeoutMs: 60000 })
    if (!result.ok) {
      report(result.errors.join('\n'), true)
      return
    }
    const frame = document.createElement('iframe')
    frame.title = 'KVUE 运行结果'
    frame.sandbox = 'allow-scripts'
    frame.src = '/frame.html'
    frame.addEventListener('load', () => {
      const channel = new MessageChannel()
      output?.close()
      output = channel.port1
      output.onmessage = ({ data }) => {
        if (data.error) report(String(data.error).slice(0, 1500), true)
        else report('编译成功 · ' + Math.round(result.compileMs) + ' ms')
      }
      frame.contentWindow.postMessage({ code: result.files[0].content, vue }, '*', [channel.port2])
    }, { once: true })
    target.append(frame)
  } catch (error) {
    report(String(error).slice(0, 1500), true)
    compiler?.dispose()
    compiler = undefined
  } finally {
    reset.disabled = sample.disabled = run.disabled = false
  }
}
restore()
run.disabled = false
