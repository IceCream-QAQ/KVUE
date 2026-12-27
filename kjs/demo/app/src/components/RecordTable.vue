<script setup lang="ts" generic="T extends { readonly id: number }">
import { ElTable, ElTableColumn } from 'element-plus'

const props = defineProps<{
  data: readonly T[]
  rowKey: keyof T & string
  field: keyof T & string
}>()
const emit = defineEmits<{ selected: [row: T] }>()
defineSlots<{ cell(scope: { row: T; index: number; select: () => void }): unknown }>()
</script>

<template>
  <ElTable :data="props.data as T[]" :row-key="rowKey" style="width: 100%">
    <ElTableColumn :prop="field" :label="field">
      <template #default="{ row, $index }">
        <slot name="cell" :row="row" :index="$index" :select="() => emit('selected', row)" />
      </template>
    </ElTableColumn>
  </ElTable>
</template>
