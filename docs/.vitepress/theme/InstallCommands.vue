<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, useId, watch } from 'vue'
import { useData } from 'vitepress'
import { Check, Copy } from 'lucide-vue-next'

const props = defineProps<{ withVite?: boolean }>()
const { localeIndex } = useData()
const en = computed(() => localeIndex.value === 'en')
const id = useId()
const managers = ['npm', 'yarn', 'pnpm', 'bun'] as const
const active = ref(0)
const includeVite = ref(props.withVite)
const commands = computed(() => {
  const tools = includeVite.value ? ' typescript@6.0.3 vite@8.4.4 @vitejs/plugin-vue@6.1.2' : ''
  const vue = includeVite.value ? ' vue@3.5.44' : ''
  return managers.map(manager => {
    const add = manager === 'npm' ? 'npm install' : manager + ' add'
    const dev = manager === 'bun' ? '-d' : '-D'
    return [
      `${add} ${dev} -E @evil-kt/kjs@0.0.7${tools}`,
      `${add} -E @icecreamqaq/kvue@0.0.3${vue}`
    ]
  })
})

const storageKey = 'kvue-package-manager'
onMounted(() => {
  try {
    const saved = sessionStorage.getItem(storageKey)
    active.value = Math.max(0, managers.findIndex(name => name === saved))
  } catch { /* Storage may be disabled. */ }
})
function select(index: number) {
  active.value = index
  try { sessionStorage.setItem(storageKey, managers[index]) } catch { /* Keep the in-page selection. */ }
}
function navigate(event: KeyboardEvent) {
  const count = managers.length
  const keys: Record<string, number> = {
    ArrowLeft: (active.value + count - 1) % count,
    ArrowRight: (active.value + 1) % count,
    Home: 0, End: count - 1
  }
  const next = keys[event.key]
  if (next === undefined) return
  event.preventDefault()
  select(next)
  document.getElementById(`${id}-tab-${next}`)?.focus()
}

const copied = ref<number | 'all' | 'error'>()
let timer: ReturnType<typeof setTimeout>
function resetCopy() {
  clearTimeout(timer)
  copied.value = undefined
}
watch([active, includeVite], resetCopy)
onUnmounted(resetCopy)
async function copy(row: number | 'all') {
  const lines = commands.value[active.value]
  resetCopy()
  let result: typeof copied.value
  try {
    await navigator.clipboard.writeText(row === 'all' ? lines.join('\n') : lines[row])
    result = row
  } catch {
    result = 'error'
  }
  if (lines !== commands.value[active.value]) return
  copied.value = result
  timer = setTimeout(resetCopy, 2000)
}
function copyLabel(index: number) {
  const name = index === 0 ? 'kjs' : 'KVUE'
  return en.value ? `Copy ${name} install command` : `复制 ${name} 安装命令`
}
</script>

<template>
  <section class="kv-install" :aria-label="en ? 'Install KVUE and kjs' : '安装 KVUE 和 kjs'">
    <div class="toolbar">
      <div role="tablist" :aria-label="en ? 'Package manager' : '包管理器'" @keydown="navigate">
        <button v-for="(manager, i) in managers" :id="`${id}-tab-${i}`" :key="manager"
          type="button" role="tab" :aria-selected="active === i" :tabindex="active === i ? 0 : -1"
          :aria-controls="`${id}-panel-${i}`" @click="select(i)">{{ manager }}</button>
      </div>
      <button type="button" class="copy-all" @click="copy('all')">
        <Check v-if="copied === 'all'" :size="15" /><Copy v-else :size="15" />
        {{ copied === 'all' ? (en ? 'Copied' : '已复制') : (en ? 'Copy all' : '复制全部') }}
      </button>
    </div>
    <div v-for="(manager, i) in managers" v-show="active === i" :id="`${id}-panel-${i}`" :key="manager"
      role="tabpanel" :aria-labelledby="`${id}-tab-${i}`">
      <div v-for="(line, row) in commands[i]" :key="row" class="command">
        <pre><code>{{ line }}</code></pre>
        <button type="button" class="copy-line" :aria-label="copyLabel(row)" :title="copyLabel(row)" @click="copy(row)">
          <Check v-if="copied === row" :size="16" /><Copy v-else :size="16" />
        </button>
      </div>
    </div>
    <div class="options">
      <label>
        <input type="checkbox" v-model="includeVite">
        {{ en ? 'Include Vue, TypeScript, Vite and its Vue plugin' : '同时安装 Vue、TypeScript、Vite 和 Vue 插件' }}
      </label>
      <span role="status" :class="{ 'visually-hidden': copied !== 'error' }">
        <template v-if="copied === 'error'">{{ en ? 'Select and copy the commands manually' : '请选中命令手动复制' }}</template>
        <template v-else-if="copied !== undefined">{{ en ? 'Copied' : '已复制' }}</template>
      </span>
    </div>
  </section>
</template>

<style scoped>
.kv-install {
  margin: 20px 0;
  border: 1px solid var(--kv-line);
  border-radius: 12px;
  background: var(--vp-code-block-bg);
  container-type: inline-size;
}
.toolbar, [role="tablist"], button, .options, label { display: flex; align-items: center; }
.toolbar, .options {
  justify-content: space-between;
  padding: 0 12px;
  background: var(--vp-c-bg);
}
.toolbar { border-radius: 12px 12px 0 0; border-bottom: 1px solid var(--kv-line); }
button { justify-content: center; color: var(--vp-c-text-2); font-size: 14px; font-weight: 550; }
button:hover, [aria-selected="true"], .copy-line:has(.lucide-check) { color: var(--vp-c-brand-1); }
[role="tab"] { padding: 0 13px; height: 48px; }
[role="tab"][aria-selected="true"] { box-shadow: inset 0 -2px var(--vp-c-brand-1); }
.copy-all, .copy-line { border-radius: 7px; height: 32px; }
.copy-all { color: var(--vp-c-brand-1); background: var(--vp-c-brand-soft); font-size: 13px; gap: 6px; padding: 0 10px; }
.copy-all:hover { background: var(--vp-code-bg); }
.copy-line { flex: none; width: 32px; }
.copy-line:hover { background: var(--vp-c-brand-soft); }
.command { display: flex; align-items: center; gap: 10px; margin: 0 12px 0 18px; padding: 10px 0; }
.command + .command { border-top: 1px solid var(--kv-line); }
pre { flex: 1; min-width: 0; margin: 0; white-space: pre-wrap; overflow-wrap: anywhere; }
pre code { font: 13px/1.85 var(--vp-font-family-mono); color: var(--vp-c-text-1); }
.options {
  flex-wrap: wrap;
  gap: 4px 10px;
  border-top: 1px solid var(--kv-line);
  border-radius: 0 0 12px 12px;
  padding: 10px 16px;
  color: var(--vp-c-text-2);
  font-size: 13px;
  line-height: 1.6;
}
label { cursor: pointer; gap: 8px; }
input { appearance: auto; width: 15px; height: 15px; flex: none; accent-color: var(--kv-accent); }
[role="status"] { color: var(--vp-c-brand-1); }
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); }
@container (max-width: 390px) {
  .toolbar { padding: 0 6px; }
  [role="tab"] { font-size: 13px; padding: 0 7px; }
  .copy-all { padding: 0 6px; gap: 4px; }
  .command { margin: 0 6px 0 12px; gap: 4px; }
  .options { padding: 10px 12px; }
}
@container (max-width: 310px) {
  [role="tab"] { padding: 0 5px; }
  .copy-all svg { display: none; }
}
</style>
