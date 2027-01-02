<script setup lang="kotlin">
import com.IceCreamQAQ.KVUE.*

var count by ref(0)
val twice by computed { count * 2 }
fun increment() {
    count++
}
</script>

<template>
  <button class="counter" @click="increment()" :title='if (count == 0) "Start" else "Again"'>
    {{ if (count == 0) "Start" else "$count / $twice" }}
  </button>
</template>

<style scoped>
.counter { padding: 0.5rem 1rem }
</style>
