package com.IceCreamQAQ.KVUE.reactive

import kotlin.reflect.KProperty

@dev.kjs.JsType("vue", "Ref", "value")
@dev.kjs.KjsInline
class RefValue<T> internal constructor(ref: com.IceCreamQAQ.KVUE.vue.Ref<T>) : ReadRef<T>(ref) {
    constructor(value: T) : this(com.IceCreamQAQ.KVUE.vue.ref(value))

    override var value: T
        get() = super.value
        set(value) { asVueRef().value = value }

    override fun asVueRef(): com.IceCreamQAQ.KVUE.vue.Ref<T> = vueRef.unsafeCast<com.IceCreamQAQ.KVUE.vue.Ref<T>>()

    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { this.value = value }
}
