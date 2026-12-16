<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted } from 'vue'
import { Check, Copy, Play, RotateCcw, Timer, CircleAlert, ArrowUpRight, CircleHelp, Square, X } from 'lucide-vue-next'
import { withBase } from 'vitepress'
import { data } from './demos.data.mts'
import { example } from '../../examples/build/compileSync/js/main/productionExecutable/kotlin/KVUE-docs-examples.mjs'
import frameSource from '../../examples/build/playground/frame.txt?url'
import { createRunner } from '../playground/runner.mjs'
import { kotlinSource } from '../playground/kotlin.mjs'
import { createLiveDiagnostics } from '../playground/diagnostics.mjs'
import { names } from '../playground/layout.mjs'
import './playground.css'
import KotlinEditor from './KotlinEditor.vue'

const hints = {
  Counter: ['计数器', '先点加号，再试试把数字换成 Element Plus 标签。', [['span("$count")','ElTag(type = "success") { text("计数 $count") }']]],
  ElementDemo: ['Element Plus', '默认关闭问候语，并在开关下方加入分隔线。', [['enabled by ref(true)', 'enabled by ref(false)'], ['if (enabled) p', 'ElDivider()\n            if (enabled) p']]],
  Scratch: ['空白', '直接在 RenderFun 里写代码，输入 El 调出组件补全。', [['        // 在这里写界面','        ElCard(header = "Hello") {\n            ElTag(type = "success") { text("KVUE") }\n        }']]],
  Greeting: ['双向绑定', '修改问候语，输入的名字会自动转成大写显示。', [['"Kotlin"', '"Kvue"'], ['"你好，$name！"', '"Hello, ${name.uppercase()}!"']]],
  Cart: ['购物车', '给每杯定价 18 元，再加上 5 元配送费。', [['quantity * 12', 'quantity * 18 + 5']]],
  FilterList: ['列表筛选', '替换候选项，试试搜索新的内容。', [['"Kotlin", "Vue", "KVUE", "KVUI"', '"苹果", "芒果", "草莓", "猕猴桃"'], ['ref("")', 'ref("果")']]]
} as const
type Name = keyof typeof hints
const blank = '@VueComponent\nclass Scratch : Component() {\n    override val body = RenderFun {\n        // 在这里写界面\n    }\n}'
const original = (name: Name) => name==='Scratch' ? blank : data[name].source.slice(data[name].source.indexOf('@VueComponent'))
const drafts = new Map<Name, string>()
const active = ref<Name>('Counter')
const source = ref(original(active.value))
const shown = ref(source.value)
const checkSource = createLiveDiagnostics()
const version = ref(0)
const mode = ref('')
const busy = ref('')
const ready = ref(false)
const standalone = frameSource.startsWith('<')
const hasCompiler = ref<boolean | null>(standalone ? false : null)
const unavailable = standalone ? '独立 HTML 仅支持模拟编译。' : '本站未启用 K2 编译器，仍可使用模拟编译和实时诊断。'
const compilers = [
  { id: 'js', label: '使用 JavaScript 模拟编译', hint: '快速预览 KVUE DSL，部分语法和运算与 Kotlin 有差异' },
  { id: 'k2', label: '使用 Kotlin K2 浏览器内编译', hint: '首次使用需下载约 32 MB 的编译器和标准库' }
] as const
type Compiler = typeof compilers[number]['id']
const compiler = ref<Compiler>('js')
const compilingK2 = ref(false)
const cancelled = ref(false)
let runner: ReturnType<typeof createRunner>
const error = ref('')
const errorOffset = ref(0)
const elapsed = ref<number | null>(null)
const dirty = computed(() => source.value !== shown.value)
const editor = ref<InstanceType<typeof KotlinEditor>>()
const guide = ref<HTMLDialogElement>()
const stage = ref<HTMLElement>()
const copied = ref('')
let copyTimer: ReturnType<typeof setTimeout>
let serial = 0

function edited(next: string) {
  source.value = next
  error.value = ''
  copied.value = ''
  drafts.set(active.value, source.value)
}
function failure(e: any) {
  error.value = String(e.message || e).slice(0,1800)
  errorOffset.value = e.offset ?? 0
}
function cancel() {
  ++serial
  runner?.stop()
  compilingK2.value = false
  cancelled.value = true
  busy.value = ''
}
function selectCompiler(next: Compiler, event: Event) {
  if (next === compiler.value || (next === 'k2' && !hasCompiler.value)) return
  compiler.value = next
  preview(event, true)
}
async function preview(event?: Event, reset = false) {
  if (!runner) return
  const started = event?.timeStamp ?? performance.now()
  if (compilingK2.value) cancel()
  const id = ++serial
  cancelled.value = false
  const code = source.value
  const name = active.value
  error.value = ''
  elapsed.value = null
  busy.value = '正在预览…'
  try {
    let module: string | undefined
    // Check the same source the editor shows, before any vModel or entry-point rewrite.
    const issue = checkSource(code, compiler.value).find((item: any) => !item.severity || item.severity === 'ERROR')
    if (issue) throw issue
    if (compiler.value === 'k2') {
      compilingK2.value = true
      busy.value = 'K2 编译中…'
      const prepared = kotlinSource(code)
      try {
        module = await runner.compile(prepared.code)
      } catch (err) {
        const message = (err as Error).message.replace(/Main\.kt:(\d+):(\d+):/g, (_,line,col) =>
          '第 ' + Math.max(1,Number(line)-prepared.lines) + ' 行 ' + col + ' 列')
        const match = message.match(/第 (\d+) 行 (\d+) 列/)
        const offset = match ? code.split('\n').slice(0,Number(match[1])-1).reduce((n,s)=>n+s.length+1,0)+Number(match[2])-1 : 0
        throw Object.assign(Error(message),{offset})
      }
    }
    if (id !== serial) return
    const result = await runner.run({id,name,source:code,reset,module})
    if (id !== serial) return
    shown.value = code
    mode.value = result === 'DSL 编译' ? 'JS 模拟' : result
    ready.value = true
    version.value++
    elapsed.value = event ? Math.round(performance.now()-started) : null
  } catch (e) {
    if (id === serial) failure(e)
  } finally {
    if (id === serial) { busy.value = ''; compilingK2.value = false }
  }
}
function showCode(next: string, event: Event) {
  edited(next)
  preview(event,true)
}
function select(name: Name, event: Event) {
  if (name === active.value) return
  active.value = name
  showCode(drafts.get(name) ?? original(name), event)
}
function goToError() {
  editor.value?.navigate(errorOffset.value)
}
function tryEdit(event: Event) {
  let next = original(active.value)
  for (const [from,to] of hints[active.value][2]) next = next.replace(from, () => to)
  edited(next)
  preview(event)
}
async function copy() {
  const src = data[active.value === 'Scratch' ? 'Counter' : active.value].source
  try {
    let prefix = src.slice(0,src.indexOf('@VueComponent'))
    if (/\bEl[A-Z]/.test(source.value) && !prefix.includes('demo.elementplus.')) prefix += 'import demo.elementplus.*\n\n'
    if (/^\s*(package|import)\s/m.test(source.value)) prefix = ''
    await navigator.clipboard.writeText(prefix + source.value + '\n')
    copied.value = '已复制'
  } catch {
    copied.value = '请手动复制'
  }
  clearTimeout(copyTimer)
  copyTimer = setTimeout(() => { copied.value = '' }, 1800)
}
onMounted(() => {
  // The small site flag never supplies executable URLs. Worker creation remains opt-in.
  const worker = standalone ? null : withBase('/playground/js/')
  if (!standalone) {
    fetch(withBase('/playground-config.json'), { cache: 'no-cache' })
      .then(res => res.ok ? res.json() : null)
      .then(config => { hasCompiler.value = config?.k2 === true })
      .catch(() => { hasCompiler.value = false })
  }
  runner = createRunner(stage.value!, frameSource, worker, failure, (message: string) => {
    if (compilingK2.value) busy.value = message
  })
  preview()
})
onUnmounted(() => { ++serial; runner?.dispose(); clearTimeout(copyTimer) })
</script>

<template>
  <main class="kv-play">
    <h1 class="pg-page-title">Playground</h1>
    <KotlinEditor ref="editor" :key="active" :name="active" :mode="compiler" :check-source="checkSource"
      :model-value="source" @update:model-value="edited" @preview="preview">
      <template #tabs>
        <div role="group" class="pg-tabs" aria-label="选择示例">
          <button v-for="file in [...names, 'Scratch']" :key="file" type="button" :aria-pressed="active === file"
            :title="file + '.kt'" @click="select(file,$event)">
            <i v-if="file!=='Scratch'" class="kv-kt-logo" aria-hidden="true"/>{{ file === 'Scratch' ? '＋ 空白' : hints[file][0] }}
            <i v-if="active === file && dirty" class="pg-dot" title="尚未预览"></i>
          </button>
        </div>
      </template>
      <template #default>
        <button @click="copy" aria-label="复制完整 Kotlin 源码" title="复制完整 Kotlin 源码">
          {{ copied }}<Check v-if="copied === '已复制'" :size="16"/><Copy v-else :size="16"/>
        </button>
        <button aria-label="还原" title="还原当前示例的源码" @click="showCode(original(active),$event)"><RotateCcw :size="15"/></button>
        <button v-if="compilingK2" class="pg-run pg-cancel" title="取消 K2 编译" @click="cancel"><Square :size="12" fill="currentColor" />取消</button>
        <button v-else class="pg-run" title="预览 (Ctrl / ⌘ + Enter)" @click="preview"><Play :size="13" fill="currentColor" />预览</button>
      </template>
    </KotlinEditor>

    <section class="pg-preview" aria-label="组件预览">
      <div class="pg-title">
        <span>运行结果</span>
        <span class="pg-status" role="status" :data-revision="version" :data-elapsed="elapsed">
          <template v-if="error">预览失败</template>
          <template v-else-if="busy">{{ busy }}</template>
          <template v-else-if="cancelled">编译已取消</template>
          <template v-else-if="dirty">有未预览的修改</template>
          <template v-else-if="elapsed !== null"><Timer :size="14"/>{{ mode }} · {{ elapsed }} ms</template>
          <template v-else>浏览器本地运行</template>
        </span>
        <button aria-label="预览说明" title="哪些修改可以快速预览？" @click="guide?.showModal()"><CircleHelp :size="17"/></button>
      </div>
      <div class="pg-compiler" role="radiogroup" aria-label="编译方式">
        <label v-for="choice in compilers" :key="choice.id" :title="choice.id === 'k2' && !hasCompiler ? unavailable : choice.hint">
          <input type="radio" name="pg-compiler" :value="choice.id" :checked="compiler === choice.id"
            :disabled="choice.id === 'k2' && !hasCompiler" @change="selectCompiler(choice.id, $event)" />
          <span><Check v-if="compiler === choice.id" :size="15" :stroke-width="3" aria-hidden="true" />{{ choice.label }}</span>
        </label>
      </div>
      <p v-if="hasCompiler === false" class="pg-standalone-note">{{ unavailable }}</p>
      <div v-if="error" class="pg-warning" role="alert"><button @click="goToError" title="定位到源码"><CircleAlert :size="17"/>{{ error }}</button></div>
      <div class="pg-stage">
        <div ref="stage" class="pg-viewport"></div>
        <div v-if="!ready" class="kv-sample sample-Counter pg-startup">
          <component :is="example('Counter')" />
        </div>
      </div>
      <div class="pg-tip">
        <p>{{ hints[active][1] }}</p>
        <button @click="tryEdit" title="用修改后的示例替换编辑区并预览">试用修改<ArrowUpRight :size="15"/></button>
      </div>
    </section>

    <dialog ref="guide" class="pg-scope" aria-labelledby="pg-guide-heading" @click.self="guide?.close()">
      <header>
        <h2 id="pg-guide-heading">哪些修改可以快速预览？</h2>
        <button aria-label="关闭说明" @click="guide?.close()"><X :size="18"/></button>
      </header>
      <p>修改 Kotlin 表达式，按 <kbd>Ctrl + Space</kbd> 补全，按 <kbd>Ctrl / ⌘ + Enter</kbd> 预览。源码留在浏览器中。</p>
      <p>可自由增删和嵌套组件，也可以只写 <code>RenderFun { … }</code>。<br>
        KVUI 常用标签可以写成 <code>p("你好")</code> 或 <code>span(content = "你好")</code>，元素 ID 请写成 <code>id = "intro"</code>。<br>
        嵌套标签用 <code>div { strong("你好") }</code>，Element Plus 组件仍用 <code>ElButton(type = "primary") { text("确定") }</code>。</p>
      <p>左侧的 JavaScript 模拟编译支持部分 Kotlin 语法，运算结果可能与 Kotlin 不同。只改渲染树时会保留当前状态，修改声明或点击还原会重新初始化。</p>
      <p v-if="hasCompiler">选择右侧的 Kotlin K2，浏览器会立即编译当前代码。首次使用需下载约 32 MB 的编译器和标准库。切换示例会保留所选模式，刷新页面后恢复为 JavaScript。请只运行你信任的代码。</p>
      <p v-else>独立 HTML 包含快速预览和 Element Plus。如需 K2 编译，请打开文档站。</p>
      <p>Element Plus 的声明已随站点预编译。K2 模式为简单组件补充入口和常用表单双向绑定，不会动态运行 KSP 或 JVM 插件。需要自定义生成代码时请使用<a :href="withBase('/guide/start.html')">本地项目</a>。</p>
    </dialog>
  </main>
</template>
