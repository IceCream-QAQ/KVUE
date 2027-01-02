<script setup lang="ts">
import Counter from "./Counter.vue"
import Heading from "./Heading.vue"
import { counterFromKotlin } from "./Bridge.kt"
import Books from "./Books.vue"
import Legacy from "./Legacy.vue"

const OtherCounter = counterFromKotlin()
if (OtherCounter !== Counter) throw Error("Kotlin and Vue imported different components")
</script>

<template>
  <Heading />
  <Counter />
  <OtherCounter />
  <Books />
  <Legacy />
</template>
