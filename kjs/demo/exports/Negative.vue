<script setup lang="ts">
import {RowPickerComponent as Picker} from "./widgets.mjs"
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
