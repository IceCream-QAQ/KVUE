<script lang="kotlin">
val languages = listOf("Kotlin", "Vue")
</script>

<template>
  <h1>{{ languages.joinToString(" + ") }}</h1>
</template>
