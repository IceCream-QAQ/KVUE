<script setup lang="kjs">
import com.IceCreamQAQ.KVUE.*

data class Book(val id: Int, val title: String)
val books = listOf(Book(1, "Kotlin"), Book(2, "Vue"))
var query by ref("")
var selected by ref<String?>(null)
</script>

<template>
  <input v-model.trim="query" placeholder="Search">
  <ul>
    <li v-for="(book, i) in books.filter { it.title.contains(query, ignoreCase = true) }" :key="book.id">
      <button @click="selected = book.title">{{ i + 1 }}. {{ book.title.uppercase() }}</button>
    </li>
  </ul>
  <output>{{ selected ?: "Choose a book" }}</output>
  <button v-if="selected != null" id="clear" @click="selected = null">Clear</button>
</template>
