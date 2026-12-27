package dual

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.reactive.RefValue
import com.IceCreamQAQ.KVUE.`fun`.jso

class RowState(var count: RefValue<Int>)
fun existing() = ref(ref(1))
fun typedProperties() {
    val state = reactive(jso("title" to "A", "pages" to 5))
    val refs = nativeRefs(state)
    val first: String = refs.title.value
    val pages: Int = nativeRef(state, "pages").value
    check(first == "A" && pages == 5)
    refs.title.value = "B"
    state.pages = 6
    val observed: String = nativeReadonlyRefs(state).title.value
    check(observed == "B" && refs.pages.value == 6)
}

fun nativeRows(): RefValue<Int> {
    typedProperties()
    val handle = ref(1)
    check(ref(handle) === handle && shallowRef(handle) === handle)
    val once: Int = existing().value
    val state = RowState(handle)
    val proxy = reactive(state)
    val visible: Int = proxy.count
    check(visible == once && visible == 1)
    check(shallowReactive(state).count === handle)
    check(reactive(arrayOf(handle))[0].value == 1)
    val raw = jso("count" to handle)
    val original: RefValue<Int> = raw.count
    val projected: Int = reactive(raw).count
    check(original === handle && projected == 1)
    val shallow = shallowReadonly(state)
    check(shallow.count.value == 1)
    val map = reactive(mutableMapOf("key" to handle))
    check(map["key"]?.value == 1)
    val locked: Int = readonly(state).count
    check(locked == 1)
    var notifications = 0
    val watcher = watch(handle, WatchOptions(flush = WatchFlush.Sync)) { _, _ -> notifications++ }
    proxy.count = 2
    val replacement = ref(3)
    proxy.asDynamic().count = replacement
    check(state.count === replacement && proxy.count == 3)
    watcher.stop()
    check(notifications == 1 && state.count === replacement && handle.value == 2)
    return handle
}
