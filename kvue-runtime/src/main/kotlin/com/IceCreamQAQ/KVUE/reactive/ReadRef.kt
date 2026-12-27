package com.IceCreamQAQ.KVUE.reactive

import kotlin.reflect.KProperty

/** A ref handle that can also back a Kotlin val, including local and top-level properties. */
@dev.kjs.KjsInline(boxedInit = true)
abstract class ReadRef<out T> internal constructor(internal val vueRef: com.IceCreamQAQ.KVUE.vue.Ref<*>) {
    init {
        // Vue must not proxy this Kotlin facade and auto-unwrap its internal native ref field.
        com.IceCreamQAQ.KVUE.vue.markRaw(this)
    }

    open val value: T get() = vueRef.value.unsafeCast<T>()

    operator fun getValue(thisRef: Any?, property: KProperty<*>): T = value

    /** Explicit escape hatch for native Vue / third-party JavaScript interop. */
    open fun asVueRef(): com.IceCreamQAQ.KVUE.vue.Ref<out T> = vueRef.unsafeCast<com.IceCreamQAQ.KVUE.vue.Ref<T>>()
}

@dev.kjs.JsType("vue", "Ref", "value")
@dev.kjs.KjsInline
class ReadonlyRef<T> internal constructor(ref: com.IceCreamQAQ.KVUE.vue.Ref<T>) : ReadRef<T>(ref)
