<script setup lang="ts">
import {ref,useTemplateRef} from "vue"
import {RowPickerComponent as Picker} from "./widgets.mjs"
const picker=useTemplateRef("picker")
const authors=[{penName:"Ada"}]
const chosen=ref("")
const first=ref("")
const rows = [{title: "Kotlin"}, {title:"Vue"}]
function select(row:typeof rows[number]) { chosen.value=row.title }
</script>
<template>
  <Picker ref="picker" :rows="rows" @selected="select">
    <template #item="{row,index,choose}">
      <button class="row" @click="choose">{{ index }}:{{ row.title }}</button>
    </template>
  </Picker>
  <Picker :rows="authors" @selected="author => author.penName.toUpperCase()">
    <template #item="{row,choose}"><button id="author" @click="choose()">{{ row.penName }}</button></template>
  </Picker>
  <button id="first" @click="first=picker!.first().title">First</button>
  <output id="chosen">{{chosen}}</output>
  <output id="initial">{{first}}</output>
</template>
