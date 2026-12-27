package com.IceCreamQAQ.KVUE

import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.reactive.ReadRef
import com.IceCreamQAQ.KVUE.reactive.ReadonlyRef
import com.IceCreamQAQ.KVUE.reactive.RefValue
import kotlin.reflect.KMutableProperty0

@dev.kjs.JsSignature("typeof import('vue').ref")
fun <T> ref(value: T): RefValue<T> = RefValue(value)
@dev.kjs.JsSignature("typeof import('vue').shallowRef")
fun <T> shallowRef(value: T): RefValue<T> = RefValue(com.IceCreamQAQ.KVUE.vue.shallowRef(value))
fun triggerRef(ref: ReadRef<*>) = com.IceCreamQAQ.KVUE.vue.triggerRef(ref.vueRef)

fun <T> computed(getter: () -> T): ReadonlyRef<T> = ReadonlyRef(com.IceCreamQAQ.KVUE.vue.computed(getter))
fun <T> computed(get: () -> T, set: (T) -> Unit): RefValue<T> =
    RefValue(com.IceCreamQAQ.KVUE.vue.computed<T>(jso("get" to get, "set" to set)))

data class RefAccessor<T>(val get: () -> T, val set: (T) -> Unit)

fun <T> customRef(factory: (track: () -> Unit, trigger: () -> Unit) -> RefAccessor<T>): RefValue<T> =
    RefValue(com.IceCreamQAQ.KVUE.vue.customRef<T> { track, trigger ->
        val accessor = factory(track, trigger)
        jso("get" to accessor.get, "set" to accessor.set)
    })

@dev.kjs.JsProjection("vue.proxy")
@dev.kjs.JsSignature("typeof import('vue').reactive")
fun <T : Any> reactive(value: T): T = com.IceCreamQAQ.KVUE.vue.reactive(value)
fun <T : Any> shallowReactive(value: T): T = com.IceCreamQAQ.KVUE.vue.shallowReactive(value)
@dev.kjs.JsProjection("vue.proxy")
@dev.kjs.JsSignature("typeof import('vue').readonly")
fun <T : Any> readonly(value: T): T = com.IceCreamQAQ.KVUE.vue.readonly(value)
@dev.kjs.JsProjection("vue.proxy")
@dev.kjs.JsSignature("typeof import('vue').shallowReadonly")
fun <T : Any> shallowReadonly(value: T): T = com.IceCreamQAQ.KVUE.vue.shallowReadonly(value)
fun <T> readonly(ref: ReadRef<T>): ReadonlyRef<T> = ReadonlyRef(com.IceCreamQAQ.KVUE.vue.readonly(ref.vueRef).unsafeCast<com.IceCreamQAQ.KVUE.vue.Ref<T>>())
fun <T> shallowReadonly(ref: ReadRef<T>): ReadonlyRef<T> = ReadonlyRef(com.IceCreamQAQ.KVUE.vue.shallowReadonly(ref.vueRef).unsafeCast<com.IceCreamQAQ.KVUE.vue.Ref<T>>())
@dev.kjs.JsProjection("vue.proxy", restore = true)
fun <T> toRaw(value: T): T = com.IceCreamQAQ.KVUE.vue.toRaw(value)
fun <T : Any> markRaw(value: T): T = com.IceCreamQAQ.KVUE.vue.markRaw(value)

private fun refTarget(value: Any?): Any? = if (value is ReadRef<*>) value.vueRef else value
fun isRef(value: Any?): Boolean = com.IceCreamQAQ.KVUE.vue.isRef(refTarget(value))
fun isReactive(value: Any?): Boolean = com.IceCreamQAQ.KVUE.vue.isReactive(refTarget(value))
fun isReadonly(value: Any?): Boolean = com.IceCreamQAQ.KVUE.vue.isReadonly(refTarget(value))
fun isShallow(value: Any?): Boolean = com.IceCreamQAQ.KVUE.vue.isShallow(refTarget(value))
fun isProxy(value: Any?): Boolean = com.IceCreamQAQ.KVUE.vue.isProxy(refTarget(value))

fun <T> unref(value: ReadRef<T>): T = value.value
fun <T> unref(value: com.IceCreamQAQ.KVUE.vue.Ref<T>): T = value.value
fun <T> unref(value: T): T = value
fun <T> toValue(source: () -> T): T = source()
fun <T> toValue(source: ReadRef<T>): T = source.value
fun <T> toValue(source: com.IceCreamQAQ.KVUE.vue.Ref<T>): T = source.value
fun <T> toValue(value: T): T = value

fun <T> toRef(getter: () -> T): ReadonlyRef<T> = ReadonlyRef(com.IceCreamQAQ.KVUE.vue.toRef<T>(getter))
fun <T> toRef(property: KMutableProperty0<T>): RefValue<T> = computed(property::get, property::set)
fun <T> toRef(ref: ReadRef<T>): ReadRef<T> = ref
fun <T> toRef(ref: RefValue<T>): RefValue<T> = ref

/** key is a native JS property name; this does not reflect Kotlin's compiled backing-field names. */
fun <T> toRef(target: Any, key: String): RefValue<T> = RefValue(com.IceCreamQAQ.KVUE.vue.toRef<T>(target, key))
fun <T> toRef(target: Any, key: String, defaultValue: T): RefValue<T> = RefValue(com.IceCreamQAQ.KVUE.vue.toRef<T>(target, key, defaultValue))

/**
 * Vue's property-ref object, retaining the original property references.
 * Use with mutable reactive records. The Map API below stays independent.
 */
@dev.kjs.JsSignature("typeof import('vue').toRefs", resultType = RefValue::class)
fun nativeRefs(target: Any): dynamic = com.IceCreamQAQ.KVUE.vue.toRefs(target)

/** A read-only view for owners that do not allow property writes. */
@dev.kjs.JsSignature("typeof import('vue').toRefs", resultType = ReadonlyRef::class, readonlyKeys = true)
fun nativeReadonlyRefs(target: Any): dynamic = com.IceCreamQAQ.KVUE.vue.toRefs(readonly(target))

/** Use the existing typed toRef overloads when a Kotlin delegate is required. */
@dev.kjs.JsSignature("typeof import('vue').toRef", resultType = RefValue::class)
fun nativeRef(target: Any, key: String): dynamic = com.IceCreamQAQ.KVUE.vue.toRef<Any?>(target, key)

/** Mapped object types become a map of explicitly untyped property refs. */
fun toRefs(target: Any): Map<String, RefValue<Any?>> {
    val refs = com.IceCreamQAQ.KVUE.vue.toRefs(target)
    val names = js("Object.keys")(refs).unsafeCast<Array<String>>()
    return names.associateWith { name -> RefValue(refs[name].unsafeCast<com.IceCreamQAQ.KVUE.vue.Ref<Any?>>()) }
}

class EffectScope internal constructor(private val scope: com.IceCreamQAQ.KVUE.vue.EffectScope) {
    val active: Boolean get() = scope.active
    fun <T> run(block: () -> T): T? {
        val result = scope.run(block)
        return if (jsTypeOf(result) == "undefined") null else result
    }
    fun stop() = scope.stop()
    fun pause() = scope.pause()
    fun resume() = scope.resume()
}

fun effectScope(detached: Boolean = false): EffectScope = EffectScope(com.IceCreamQAQ.KVUE.vue.effectScope(detached))
fun getCurrentScope(): EffectScope? {
    val scope = com.IceCreamQAQ.KVUE.vue.getCurrentScope()
    return if (scope == null) null else EffectScope(scope)
}
fun onScopeDispose(callback: () -> Unit) = com.IceCreamQAQ.KVUE.vue.onScopeDispose(callback)
