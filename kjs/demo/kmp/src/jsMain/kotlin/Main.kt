package dual

import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.buildVNodes

fun main() {
    verifyTypes()
    val ref = com.IceCreamQAQ.KVUE.ref(1)
    val nested = com.IceCreamQAQ.KVUE.ref(ref)
    check(nested.value === ref && nested.value.value == 1)
    val host: dynamic = js("globalThis")
    host.dualRows = { RenderFun { books(arrayOf(Book("Shared", 1))) { host.chosen = it } }.buildVNodes()[0] }
    println("KMP RowPicker OK")
}
