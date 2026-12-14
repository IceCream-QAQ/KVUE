<script setup lang="ts">
import { ref, computed, onUnmounted } from 'vue'
import { Check, Copy, RotateCcw, Play } from 'lucide-vue-next'
import { example } from '../../examples/build/compileSync/js/main/productionExecutable/kotlin/KVUE-docs-examples.mjs'
import { data } from './demos.data.mts'

const props = defineProps<{ names: string[] }>()
const name = ref(props.names[0])
const source = computed(() => data[name.value])
const demo = computed(() => example(name.value))
const revision = ref(0)
const message = ref('')
let timer: ReturnType<typeof setTimeout>
function select(next: string) {
  name.value = next
  message.value = ''
}
async function copy() {
  try {
    await navigator.clipboard.writeText(source.value.source + '\n')
    message.value = '已复制'
  } catch {
    message.value = '请手动复制'
  }
  clearTimeout(timer)
  timer = setTimeout(() => { message.value = '' }, 1800)
}
onUnmounted(() => clearTimeout(timer))
</script>

<template>
  <section class="kv-demo" aria-label="Kotlin 交互示例">
    <div class="kv-demo-top">
      <div class="kv-files" role="group" aria-label="选择示例">
        <button v-for="file in names" :key="file" type="button" :disabled="names.length === 1" :aria-pressed="file === name" @click="select(file)">
          <i aria-hidden="true"></i>{{ file }}.kt
        </button>
      </div>
      <button type="button" class="kv-small-btn kv-copy" @click="copy" title="复制完整 Kotlin 源码（含导入）" aria-label="复制完整 Kotlin 源码">
        <span aria-live="polite">{{ message }}</span>
        <Check v-if="message === '已复制'" :size="17" /><Copy v-else :size="17" />
      </button>
    </div>
    <div class="kv-source" v-html="source.html"></div>
    <div class="kv-output">
      <div class="kv-output-title"><Play :size="13" fill="currentColor" />运行结果</div>
      <div class="kv-sample" :class="'sample-' + name" aria-live="polite">
        <component :is="demo" :key="name + revision" />
      </div>
      <button type="button" class="kv-small-btn kv-reset" aria-label="重新运行示例" title="重新运行示例" @click="revision++">
        <RotateCcw :size="17" />
      </button>
    </div>
  </section>
</template>
