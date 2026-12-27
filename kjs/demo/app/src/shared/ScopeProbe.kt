package dual

import com.IceCreamQAQ.KVUE.*

@OptIn(kotlin.js.ExperimentalJsExport::class)
@JsExport
fun scopeProbe(): dynamic {
    val outer = effectScope()
    val count = ref(0)
    val log: dynamic = js("[]")
    val view: dynamic = js("({})")
    view.value = outer.run {
        check(getCurrentScope()?.active == true)
        onScopeDispose { log.push("outer") }
        val child = effectScope()
        child.run {
            onScopeDispose { log.push("child") }
            watch(count, WatchOptions(flush = WatchFlush.Sync)) { next, _ -> log.push(next) }
        }
        17
    }
    check(getCurrentScope() == null)
    val expected = IllegalStateException("scope")
    try { outer.run<Int> { throw expected } }
    catch (failure: IllegalStateException) { view.sameError = failure === expected }
    check(getCurrentScope() == null)
    view.missing = outer.run<dynamic> { js("void 0") }
    view.empty = outer.run<String?> { null }
    count.value++
    outer.pause()
    count.value++
    count.value++
    outer.resume()
    outer.stop()
    outer.stop()
    count.value++
    view.active = outer.active
    view.events = log
    return view
}
