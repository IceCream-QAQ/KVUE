<script setup lang="ts">
import {defineComponent,type SlotsType,type PropType} from "vue"
type Book = {title:string}
const Picker=defineComponent({
 props:{rows:{type:Array as PropType<Book[]>,required:true}},
 emits:{selected:(row:Book)=>true},
 slots:Object as SlotsType<{item:{row:Book,index:number,choose:()=>void}}>
})
const rows = [{title:"Kotlin"}]
</script>
<template>
 <Picker />
 <Picker :rows="17" />
 <Picker :rows="rows" @selected="(row: boolean) => String(row)">
   <template #item="{ row }">{{ row.missing }}</template>
 </Picker>
 <Picker :rows="rows"><template #notASlot>bad</template></Picker>
</template>
