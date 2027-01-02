# KVUE runtime and Vue APIs

The runtime uses Vue 3.5.44.\
Start with the Kotlin API and import native JavaScript bindings when a library requires them.

| Package | Contents |
| --- | --- |
| `com.IceCreamQAQ.KVUE.*` | Delegates, watchers, lifecycle hooks, typed injection and effect scopes |
| `com.IceCreamQAQ.KVUE.vdom.*` | Render blocks, built-ins, fragments and dynamic components |
| `com.IceCreamQAQ.KVUE.vue.*` | Vue's native JavaScript exports, including options, slots and attributes in their JavaScript form |

## Events, styles and component references

Each component call returns a specific generated node, such as `CounterNode`.\
KVUE generates event methods from `@Emit`, imported emits declarations and recognized listener props.\
These methods use the same types as the original function parameters.

```kotlin
import com.IceCreamQAQ.KVUE.vdom.knode.css
import com.IceCreamQAQ.KVUE.vdom.knode.style

Counter(onChanged = { value -> println(value) })
    .css { +"counter"; add("active", enabled) }
    .style { this["color"] = "red"; this["marginTop"] = "8px" }
    .onChanged { value -> save(value) }
```

`css` sets class names and `style` merges inline CSS. Both retain the node's concrete type.\
Supply stylesheets, selectors and pseudo-classes separately.

The listener passed as an argument runs first.\
Chained listeners follow in order without replacing one another or the write performed by `vModel`.\
Each render constructs a new listener configuration.\
Vue updates the VNode without accumulating subscriptions.

One root receives fallthrough attributes.\
An empty component returns a comment and multiple roots produce a fragment.\
Choose where to apply attributes in a multi-root component.\
Directives, `show` and transitions need an actual element root.\
Use a `Fragment` to preserve child identity when the root count changes.\
See [Directives and built-ins](../directives-and-builtins.md).

### Expose methods and properties

Mark only the members you want callers to access.

```kotlin
@Expose
fun reset(value: Int): Int {
    count = value
    return count
}

@Expose
var count by ref(0)
```

The generator creates a `CounterInstance` facade.\
It connects functions and accessors bound to the current Kotlin instance to Vue's `expose()`.\
Use `@Expose(name = "js-name")` to specify a JavaScript name.

Methods can use the component's type parameters but cannot declare their own. They must be accessible and cannot use `suspend`, extension receivers, default arguments or `vararg`.\
Expose a wrapper for more complex functions.\
A property can be a `val` or a `var` with an accessible setter.\
Keep `@Expose` separate from `@Prop` and `@Emit`.

```kotlin
// Create the reference once in the parent, outside the render function.
private val child = CounterVue.ref() // ComponentRef<CounterInstance>
private val instance by child       // Optional read-only delegate

override val body = RenderFun {
    Counter().ref(child).onChanged { /* ... */ }
    button(onClick = { child.value?.reset(0) }) { text("Reset") }
}
```

`ComponentRef` is a read-only, shallow reactive handle. Observe it with `watch(child)`.\
Its value is null before mounting and after unmounting.\
Updates retain the same facade. Remounting creates a new one.

Use one reference per component position. In lists, keep a separate reference per key.\
Wait for an async component to mount before accessing it.\
`asDynamic()` exposes Vue's public proxy.\
Functional JavaScript components have no instance, so KVUE omits `ref()` for them.

## ref and computed

```kotlin
import com.IceCreamQAQ.KVUE.*

val counter = ref(0)
var count by counter
val doubled by computed { count * 2 }
var editable by computed(get = { count * 2 }, set = { count = it / 2 })

counter.value = 2       // count becomes 2
editable = 10          // The setter changes count to 5
```

`RefValue<T>` supports both `.value` and Kotlin delegation with `by`.\
Use it for component or class members, top-level properties and local variables.\
`ReadRef<T>` offers read access.\
A read-only computed value returns `ReadonlyRef<T>`, which can only back a `val`.\
`Component` includes convenience methods for `ref`, `shallowRef` and `computed`.

Other helpers include `triggerRef`, `customRef`, `reactive`, `readonly`, `shallowReactive`, `shallowReadonly`, `isRef`, `isReactive`, `isReadonly`, `isShallow`, `isProxy`, `toRaw`, `markRaw`, `unref`, `toValue`, `toRef` and `toRefs`.

```kotlin
val writable = toRef(state::count)   // Use the Kotlin getter and setter
val readable = toRef { state.count + 1 }
writable.value = 3

val delayed = customRef<Int> { track, trigger ->
    var stored = 0
    RefAccessor(
        get = { track(); stored },
        set = { stored = it; trigger() },
    )
}
```

### Vue refs in KMP and KJS

Both support `by`, `.value` and `watch(counter)`. Use `counter.asVueRef()` in either setup to pass a native Vue ref to a JavaScript library.

| KVUE 0.0.3 | KMP with Gradle | KJS with Vite |
| --- | --- | --- |
| `val counter = ref(0)` | The `RefValue` wrapper is marked with `markRaw` and is distinct from the underlying Vue ref. | `counter` and `counter.asVueRef()` are the same Vue ref. |
| `counter` as a field of a plain JS object passed to `reactive` | Reading the field returns the wrapper. | Vue's deep proxy unwraps the field. Assignments to that field write back to the ref. |
| `ComponentRef` | Retains its component reference wrapper. | Also retains the wrapper. |

Use `shallowReactive` to retain native refs on object fields. Use KVUE's `isRef` to check a value of unknown type.

### Property refs for JS objects

Since `0.0.3`, use `nativeRef` for a single property, `nativeRefs` for all properties or `nativeReadonlyRefs` for a read-only view.

```kotlin
import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.`fun`.jso

fun verifyPropertyRefs() {
    val state = reactive(jso("pages" to 5))
    val fields = nativeRefs(state)
    val page = nativeRef(state, "pages")
    val view = nativeReadonlyRefs(state)
    fields.pages.value = 6
    check(page.value == 6 && view.pages.value == 6)
}
```

These functions require actual JS field names. KMP returns `dynamic` and KJS infers types for known fields. Use `toRef<Int>(state, "pages")` for a Kotlin delegate. KVUE's `toRefs(state)` returns a Map on both stacks.

## Watch delegated properties

Import `com.IceCreamQAQ.KVUE.*`, `com.IceCreamQAQ.KVUE.annotation.VueComponent` and `com.IceCreamQAQ.KVUE.vdom.RenderFun` for this example.

```kotlin
@VueComponent
class Counter : Component() {
    private var count by ref(0)
    private val doubled by computed { count * 2 }

    init {
        watch(::count) { value, old ->
            println("$old -> $value")
        }
        watch({ doubled }, WatchOptions(immediate = true)) { value, old ->
            if (isInitial) println("Initial value $value")
            onCleanup { /* Cancel the previous request or release resources */ }
        }
        watchEffect {
            println(count)
            onCleanup { /* Clean up this run */ }
        }
    }

    override val body = RenderFun { /* ... */ }
}
```

`watch` accepts a getter, a bound property reference, a Kotlin ref handle or a native `com.IceCreamQAQ.KVUE.vue.Ref<T>`.\
Vue tracks the underlying ref when the getter runs.\
This requires neither access to `$delegate` nor a compiler transformation.

Use `watch(::count)` for a member and `watch({ count })` for a local variable.\
Kotlin cannot take a property reference to a local variable.\
`watch(count)` passes a snapshot. Watching works with read-only properties too.

A callback has type `WatchContext.(T, T?) -> Any?`.

- On the first `immediate` call, the old value is null.\
  Use `isInitial` to distinguish this case from an earlier value that was actually null.
- `onCleanup { … }` belongs to the current run. Use it to cancel pending work.\
  Vue receives any JavaScript promise returned by the callback.
- Register `onWatcherCleanup { … }` synchronously while a watcher is active.\
  Use `failSilently = true` to ignore a missing active watcher.

```kotlin
val handle = watch(counter, WatchOptions(flush = WatchFlush.Sync)) { value, _ ->
    println(value)
}
handle.pause()
handle.resume()
handle.stop()  // Or call handle()

watchMany({ state.count }, { state.name }) { values, oldValues ->
    // Values use List<Any?>. The first immediate call has no old values.
}
```

`watchMany` passes an array of getters to Vue, preserving Vue's comparison and batching behavior.\
Watch a `shallowRef` handle directly to receive forced notifications from `triggerRef`.\
A getter uses its own comparison rules.

`WatchOptions` accepts `immediate`, `once`, `flush`, `deep`, `depth`, `onTrack` and `onTrigger`.\
Choose either `deep` or a numeric `depth`. Leaving both unset preserves Vue's default.\
Use `watchReactive(state)` for reactive objects.\
After an in-place mutation, the old and new values may reference the same object.

`WatchFlush` provides `Pre`, `Post` and `Sync`.\
You can also use `watchPostEffect` and `watchSyncEffect`.\
See [Vue watchers](https://vuejs.org/api/reactivity-core.html#watch) for scheduling, cleanup and automatic stopping.

## Lifecycle, injection and scopes

KVUE constructs each class during Vue's `setup`.\
Register hooks and watchers in property initializers or `init`.

```kotlin
val counterKey = injectionKey<ReadRef<Int>>("counter")  // Import ReadRef from com.IceCreamQAQ.KVUE.reactive

// Parent init block
provide(counterKey, counter)
onMounted { /* DOM mounted */ }
onUnmounted { /* Component unmounted */ }

// Child members
private val count by requireInject(counterKey)
private val inputElement by useTemplateRef<Any>("input")
```

Connect a template ref using `ElementNode.property("ref", "input")` or KVUI's `attributes = mapOf("ref" to "input")`.\
The element becomes available after mounting and returns to null after unmounting.

The runtime supports hooks before and after mounting, updating and unmounting, plus activation, deactivation, error capture, render tracking, render triggering and server prefetch.\
Return `false` from `onErrorCaptured` to stop propagation.\
Follow the [Vue lifecycle rules](https://vuejs.org/api/composition-api-lifecycle.html). Browser tests do not exercise server execution.

`injectionKey<T>()` creates a JavaScript symbol and connects the provider's type to the consumer's type.

- `inject(key)` quietly returns null for a missing value.
- `inject(key, default)` and `injectFactory(key) { … }` supply a default.\
  Providing an explicit null suppresses the factory.
- `requireInject(key)` throws when no provider exists.
- Pass typed keys to `com.IceCreamQAQ.KVUE.vue.App.provide` and read them inside `app.runWithContext { … }`.\
  The native layer also accepts [Vue string keys](https://vuejs.org/api/composition-api-dependency-injection.html).

```kotlin
val scope = effectScope()
scope.run {
    watchEffect { println(counter.value) }
    onScopeDispose { /* Release resources */ }
}
scope.pause()
scope.resume()
scope.stop()
```

`getCurrentScope()` returns the active scope. Calling `run` on a stopped scope returns null.\
Vue stops watchers created synchronously during setup when the component unmounts.\
Explicitly stop detached scopes and watchers created outside a component.\
See [Vue effect scopes](https://vuejs.org/api/reactivity-advanced.html#effectscope).

## Native exports and type boundaries

The `vue` package exports `App`, `AppConfig`, `createApp`, `createSSRApp`, `nextTick`, `defineComponent`, `defineAsyncComponent`, `h` and utilities for VNodes, prop merging, component and directive resolution, event modifiers and built-ins.\
`getCurrentInstance`, `useAttrs` and `useSlots` keep dynamic objects.\
The Kotlin layer wraps `useId` and read-only `useTemplateRef`.\
Native `useModel` returns a ref without TypeScript's modifier tuple and mapped generics.

- Kotlin does not reproduce the conditional and mapped types of `UnwrapRef`, `DeepReadonly` or `DefineComponent`.\
  Object proxies retain the static type `T` even when JavaScript unwraps nested refs.
- Vue enforces `readonly` on objects at runtime. Kotlin `var` declarations retain their type.\
  Ref wrappers have a separate read-only type.
- `toRefs` returns `Map<String, RefValue<Any?>>`.\
  `toRef<T>(object, "key")` needs an actual JavaScript property name.\
  For Kotlin, prefer a bound reference such as `toRef(state::count)`.
- Convert Kotlin collections explicitly when a JavaScript API needs native arrays, maps or sets.
- Native options, slots, attributes and async loaders can use `dynamic`.\
  Use `com.IceCreamQAQ.KVUE.defineAsyncComponent` and the `vdom` built-ins for typed Kotlin wrappers.
- Vue single-file component macros such as `defineProps`, `defineEmits` and `defineModel` are compile-time features outside the Kotlin runtime API.

Use `createApp(ComponentVue.definition)` in Kotlin or `com.IceCreamQAQ.KVUE.vue.createApp(ComponentVue.definition.vue)` through the native API.

Run `./gradlew :kvue-runtime:jsBrowserTest` to check delegates, computed values, watcher cleanup and scheduling, scopes, lifecycle hooks, injection, template refs, teardown and native rendering.
