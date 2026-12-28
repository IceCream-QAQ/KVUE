<script setup lang="ts" generic="T extends {}">
import {useTemplateRef} from "vue"
import {RowPickerComponent as Picker} from "./widgets.mjs"
const props=defineProps<{rows: readonly T[]}>()
const current=defineModel<T>({required:true})
const emit=defineEmits<{selected:[value:T]}>()
defineSlots<{item(value:{row:T,index:number,choose:()=>void}):unknown}>()
const inner=useTemplateRef("inner")
function first():T {
  if(!inner.value) throw Error("Picker is not mounted")
  return inner.value.first()
}
defineExpose({first})
function select(row:T) { current.value=row; emit("selected",row) }
</script>
<template>
  <Picker ref="inner" :rows="props.rows" @selected="select">
    <template #item="{row,index,choose}"><slot name="item" :row="row" :index="index" :choose="choose"/></template>
  </Picker>
</template>
