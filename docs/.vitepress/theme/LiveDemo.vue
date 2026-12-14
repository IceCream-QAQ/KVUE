<script setup lang="ts">
import { ref, computed, onUnmounted } from 'vue'
import { useData } from 'vitepress'
import { Check, Copy, RotateCcw, Play } from 'lucide-vue-next'
import { example } from '../../examples/build/compileSync/js/main/productionExecutable/kotlin/KVUE-docs-examples.mjs'
import { data } from './demos.data.mts'

const props = defineProps<{ names: string[] }>()
const { localeIndex } = useData()
const en = computed(() => localeIndex.value === 'en')
const copyLabel = computed(() => en.value ? 'Copy Kotlin source with imports' : '复制完整 Kotlin 源码（含导入）')
const resetLabel = computed(() => en.value ? 'Reset example' : '重新运行示例')
const name = ref(props.names[0])
const source = computed(() => data[name.value])
const demo = computed(() => example(name.value))
const revision = ref(0)
const message = ref<'' | 'copied' | 'error'>('')
const copyStatus = computed(() => {
  if (message.value === 'copied') return en.value ? 'Copied' : '已复制'
  if (message.value === 'error') return en.value ? 'Copy manually' : '请手动复制'
  return ''
})
let timer: ReturnType<typeof setTimeout>
function select(next: string) {
  name.value = next
  message.value = ''
}
async function copy() {
  try {
    await navigator.clipboard.writeText(source.value.source + '\n')
    message.value = 'copied'
  } catch {
    message.value = 'error'
  }
  clearTimeout(timer)
  timer = setTimeout(() => { message.value = '' }, 1800)
}
onUnmounted(() => clearTimeout(timer))
</script>

<template>
  <section class="kv-demo" :aria-label="en ? 'Interactive Kotlin example' : 'Kotlin 交互示例'">
    <div class="kv-demo-top">
      <div class="kv-files" role="group" :aria-label="en ? 'Choose an example' : '选择示例'">
        <button v-for="file in names" :key="file" type="button" :disabled="names.length === 1" :aria-pressed="file === name" @click="select(file)">
          <i aria-hidden="true"></i>{{ file }}.kt
        </button>
      </div>
      <button type="button" class="kv-small-btn kv-copy" @click="copy" :title="copyLabel" :aria-label="copyLabel">
        <span aria-live="polite">{{ copyStatus }}</span>
        <Check v-if="message === 'copied'" :size="17" /><Copy v-else :size="17" />
      </button>
    </div>
    <div class="kv-source" v-html="source.html"></div>
    <div class="kv-output">
      <div class="kv-output-title"><Play :size="13" fill="currentColor" />{{ en ? 'Result' : '运行结果' }}</div>
      <div class="kv-sample" :class="'sample-' + name" aria-live="polite">
        <component :is="demo" :key="name + revision" />
      </div>
      <button type="button" class="kv-small-btn kv-reset" :aria-label="resetLabel" :title="resetLabel" @click="revision++">
        <RotateCcw :size="17" />
      </button>
    </div>
  </section>
</template>
