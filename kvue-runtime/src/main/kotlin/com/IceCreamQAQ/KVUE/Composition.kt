package com.IceCreamQAQ.KVUE

import com.IceCreamQAQ.KVUE.`fun`.toJavaScriptObject
import com.IceCreamQAQ.KVUE.reactive.ReadonlyRef

typealias InjectionKey<T> = com.IceCreamQAQ.KVUE.vue.InjectionKey<T>

fun <T> injectionKey(description: String? = null): InjectionKey<T> =
    (if (description == null) js("Symbol")() else js("Symbol")(description)).unsafeCast<InjectionKey<T>>()

fun <T> provide(key: InjectionKey<T>, value: T) = com.IceCreamQAQ.KVUE.vue.provide(key, value)
fun provide(key: String, value: Any?) = com.IceCreamQAQ.KVUE.vue.provide(key, value)

fun <T> inject(key: InjectionKey<T>): T? {
    // Optional lookup has an explicit undefined default, so an absent key does not warn.
    val value = com.IceCreamQAQ.KVUE.vue.inject(key.unsafeCast<InjectionKey<Any?>>(), js("undefined"))
    return if (jsTypeOf(value) == "undefined") null else value.unsafeCast<T>()
}
fun <T> inject(key: InjectionKey<T>, defaultValue: T): T = com.IceCreamQAQ.KVUE.vue.inject(key, defaultValue)
fun <T> injectFactory(key: InjectionKey<T>, factory: () -> T): T = com.IceCreamQAQ.KVUE.vue.inject(key, factory, true)
fun <T> requireInject(key: InjectionKey<T>): T {
    val missing = Any()
    val value = com.IceCreamQAQ.KVUE.vue.inject(key.unsafeCast<InjectionKey<Any?>>(), missing)
    check(value !== missing) { "Required injection was not provided." }
    return value.unsafeCast<T>()
}
fun hasInjectionContext(): Boolean = com.IceCreamQAQ.KVUE.vue.hasInjectionContext()

fun onBeforeMount(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onBeforeMount(callback)
fun onMounted(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onMounted(callback)
fun onBeforeUpdate(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onBeforeUpdate(callback)
fun onUpdated(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onUpdated(callback)
fun onBeforeUnmount(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onBeforeUnmount(callback)
fun onUnmounted(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onUnmounted(callback)
fun onActivated(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onActivated(callback)
fun onDeactivated(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onDeactivated(callback)
fun onServerPrefetch(callback: () -> Any?) = com.IceCreamQAQ.KVUE.vue.onServerPrefetch(callback)
fun onErrorCaptured(callback: (error: Any?, instance: dynamic, info: String) -> Boolean?) = com.IceCreamQAQ.KVUE.vue.onErrorCaptured(callback)
fun onRenderTracked(callback: (DebuggerEvent) -> Unit) = com.IceCreamQAQ.KVUE.vue.onRenderTracked(callback)
fun onRenderTriggered(callback: (DebuggerEvent) -> Unit) = com.IceCreamQAQ.KVUE.vue.onRenderTriggered(callback)

fun getCurrentInstance(): dynamic = com.IceCreamQAQ.KVUE.vue.getCurrentInstance()
fun useAttrs(): dynamic = com.IceCreamQAQ.KVUE.vue.useAttrs()
fun useSlots(): dynamic = com.IceCreamQAQ.KVUE.vue.useSlots()
fun useId(): String = com.IceCreamQAQ.KVUE.vue.useId()
fun <T> useTemplateRef(key: String): ReadonlyRef<T?> = ReadonlyRef(com.IceCreamQAQ.KVUE.vue.useTemplateRef<T>(key))

fun createApp(component: VueComponentType, props: Map<String, Any?> = emptyMap()): com.IceCreamQAQ.KVUE.vue.App =
    com.IceCreamQAQ.KVUE.vue.createApp(component.vue, props.toJavaScriptObject())
