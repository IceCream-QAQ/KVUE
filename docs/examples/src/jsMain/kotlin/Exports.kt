@file:OptIn(ExperimentalJsExport::class)

import demo.CartVue
import demo.CounterVue
import demo.FilterListVue
import demo.GreetingVue

// VitePress mounts these definitions as ordinary Vue components.
@JsExport
fun example(name: String): dynamic = when (name) {
    "Counter" -> CounterVue.definition.vue
    "Greeting" -> GreetingVue.definition.vue
    "Cart" -> CartVue.definition.vue
    "FilterList" -> FilterListVue.definition.vue
    else -> error("Unknown documentation example: $name")
}
