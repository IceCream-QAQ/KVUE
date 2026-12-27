package dual

import com.IceCreamQAQ.KVUE.*

private class Tracked {
    var count by ref(0)
}

@OptIn(kotlin.js.ExperimentalJsExport::class)
@JsExport
fun watchProbe(): dynamic {
    val sync = WatchOptions(flush = WatchFlush.Sync)
    val model = Tracked()
    var getterCalls = 0
    var propertyCalls = 0
    var pairCalls = 0
    val getter = watch({ model.count }, sync) { n, old ->
        check(n == 1 && old == 0)
        getterCalls++
    }
    val property = watch(model::count, sync) { n, old ->
        check(n == 1 && old == 0)
        propertyCalls++
    }
    val pair = watchMany({ model.count }, { "row" }, options = sync) { next, old ->
        check(next == listOf(1, "row") && old == listOf(0, "row"))
        pairCalls++
    }
    model.count++
    getter()
    property.stop()
    pair.stop()
    model.count++
    check(getterCalls == 1 && propertyCalls == 1 && pairCalls == 1)

    val input = ref<Int?>(null)
    val events: dynamic = js("[]")
    val handle = watch(input, sync.copy(immediate = true)) { value, old ->
        events.push(arrayOf(isInitial, value, old))
        onCleanup { events.push(arrayOf("cleanup", value)) }
    }
    val result: dynamic = js("({})")
    result.events = events
    result.handle = handle
    result.write = { n: Int -> input.value = n }
    result.pause = { handle.pause() }
    result.resume = { handle.resume() }
    result.stop = { handle.stop() }
    result.dispose = { handle() }
    return result
}
