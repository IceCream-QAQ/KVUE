<script lang="kjs">
import com.IceCreamQAQ.KVUE.ref
import com.IceCreamQAQ.KVUE.`fun`.jso

fun setup() = jso("expanded" to ref(false))
</script>

<template expressions="js">
  <button id="toggle" @click="expanded = !expanded">{{ expanded ? 'Less' : 'More' }}</button>
</template>
