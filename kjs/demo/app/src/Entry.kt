@file:OptIn(kotlin.js.ExperimentalJsExport::class)

package dual

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.`fun`.jso

@JsExport fun bookshelf(): dynamic {
    verifyTypes()
    return ShelfVue.definition.vue
}

@JsExport fun recordProbe() = jso("title" to "Shelf", "meta" to jso("pages" to 8))
@JsExport fun reactiveProbe(): Int {
    val initialBook = jsDefaultExport(jso("default" to recordProbe()))
    val state = reactive(initialBook)
    val refs = com.IceCreamQAQ.KVUE.vue.toRefs(state)
    val name: String = refs.title.value
    val book = ref(state)
    val total = computed { book.value.meta.pages + name.length }
    val initial: Int = total.value
    var seen = 0
    val subscription = watch(total, WatchOptions(flush = WatchFlush.Sync)) { value, _ -> seen = value }
    refs.meta.value.pages = 12
    subscription.stop()
    check(seen == total.value && seen == initial + 4)
    return seen
}
