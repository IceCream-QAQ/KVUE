<script setup lang="ts" generic="T">
type Cell<R> = { row: R; index: number; info: { current: R }; previous?: R; select: () => void }
const props = defineProps<{ rows: readonly T[] }>()
const model = defineModel<T>({required:true})
const emit = defineEmits<{ (event: 'select', row: T): void }>()
defineSlots<{
  item(scope: Cell<T>): unknown
  footer?(scope: { count: number }): unknown
}>()
defineExpose<{ first: () => T }>({first: () => props.rows[0]!})
function choose(row: T) { model.value = row; emit('select', row) }
</script>
<template>
  <section class="grid">
    <slot v-for="(row, index) in rows" :key="index" name="item"
          :row="row" :index="index" :info="{ current: row }" :previous="rows[index-1]" :select="() => choose(row)" />
    <slot name="footer" :count="rows.length" />
  </section>
</template>
