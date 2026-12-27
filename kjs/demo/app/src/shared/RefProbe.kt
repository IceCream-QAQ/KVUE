package dual

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.reactive.ReadRef
import com.IceCreamQAQ.KVUE.reactive.RefValue

private class RefHolder<T>(val element: T)
private class Counter {
    var member by ref(3)
}
fun readonlyNumber() = computed { 42 }

private fun <T> retain(x: T): T = x
private fun <T> throughBase(x: ReadRef<T>): T = x.value

// Exercise exactly the same Kotlin program with the stock linker and kjs.
// The JavaScript test distinguishes the two representations at the boundary.
@OptIn(kotlin.js.ExperimentalJsExport::class)
@JsExport
fun refProbe(): dynamic {
    val handle = ref(1)
    val raw = handle.asVueRef()
    val stored = RefHolder(retain(handle))
    val erased: Any = listOf(retain(stored.element)).single()
    check(retain(handle) === handle && erased === handle)
    var count by stored.element
    val doubled by computed { count * 2 }
    val history: dynamic = js("[]")
    val watcher = watch(handle, WatchOptions(flush = WatchFlush.Sync)) { next, _ -> history.push(next) }
    val member = Counter()
    member.member++
    check(member.member == 4)
    var reads = 0
    var writes = 0
    val readonly = computed { reads++; count + 1 }
    val byRead by retain(readonly)
    check(throughBase(readonly) == 2 && byRead == 2 && reads == 1)
    val component = ComponentRef<String> { it.toString() }
    check(throughBase(component) == null)
    val writable = computed(get = { count * 2 }, set = { writes++; count = it / 2 })
    val shallow = shallowRef(arrayOf(1))
    var triggers = 0
    val shallowWatcher = watch(shallow, WatchOptions(flush = WatchFlush.Sync)) { _, _ -> triggers++ }
    shallow.value[0]++
    check(triggers == 0)
    triggerRef(shallow)
    check(triggers == 1)
    shallowWatcher.stop()
    var evaluations = 0
    fun select(): RefValue<Int> { evaluations++; return stored.element }
    select().value += 1
    check(evaluations == 1 && count == 2 && doubled == 4 && throughBase(handle) == 2)
    check(isRef(erased) && unref(handle) == 2)
    check(RefValue(9).value == 9)
    val probe: dynamic = js("({})")
    probe.member = member.member
    probe.raw = raw
    probe.handle = erased
    probe.shallow = shallow
    probe.computed = writable
    probe.locked = readonly
    probe.nativeLocked = readonly.asVueRef()
    probe.readOnlyValue = { byRead }
    probe.reads = { reads }
    probe.writes = { writes }
    probe.setDouble = { n: Int -> writable.value = n }
    probe.read = { count }
    probe.write = { n: Int -> count = n }
    probe.double = { doubled }
    probe.history = history
    probe.stop = { watcher.stop() }
    return probe
}
