<script setup>
import LiveDemo from '../../.vitepress/theme/LiveDemo.vue'
</script>

# State and two-way binding

## Reactive state

Vue cannot observe assignments to an ordinary Kotlin property.\
Delegate writable state to `ref` and use `computed` for values derived from it.

```kotlin
private var quantity by ref(1)
private val total by computed { quantity * 12 }
```

When `quantity` changes, components that read `total` get the new price. [Try the shopping cart](../examples.md#computed-values).

Delegation works the same way in KMP and KJS. When passing a ref to JavaScript or storing it in a reactive object, see [Vue refs in KMP and KJS](../api/runtime.md#vue-refs-in-kmp-and-kjs).

## Two-way binding

Pass a writable property to `vModel`. Type a name in the input.\
The handler writes the new value back into `name` and the greeting reads it on the next render.

<LiveDemo :names="['Greeting']" />

`vModel` is an alias for `bindModelValue`.\
The KVUE compiler plugin turns the binding into a read and a callback that writes the new value.\
For a text input, the result is equivalent to the following code.

```kotlin
import com.IceCreamQAQ.KVUE.provided

// Inside RenderFun
input(
    modelValue = provided(name),
    onUpdateModelValue = { name = it as String }
)
```

- The target must be writable.\
  A `val`, a computed expression or an inaccessible setter triggers a diagnostic.
- Choose one binding per prop.\
  Using `vModel` together with `bindModelValue`, the explicit prop or its update callback causes a conflict.
- A custom component with `visible` and `update:visible` gets a `bindVisible` parameter.\
  Only the `modelValue` pair gets the additional `vModel` alias.

The type written back depends on the form element. See [native form bindings](../api/kvui.md#native-form-bindings).

### Boolean write-back

When `vModel` or `bindModelValue` targets a writable **non-nullable `Boolean`**, the compiler converts the update value using JavaScript's `Boolean(value)` rules before assignment.\
An Element Plus switch can emit booleans, numbers or strings, so you can bind it directly to a Boolean ref.

```kotlin
private var enabled by ref(true)

override val body = RenderFun {
    ElSwitch(vModel = enabled)
}
```

| Update value | Value assigned to `enabled` |
| --- | --- |
| `false`, `0`, `-0`, `0n`, `NaN`, the empty string, `null`, `undefined` | `false` |
| `true`, nonzero numbers, nonempty strings, ordinary objects and arrays | `true` |

**The strings `"false"` and `"0"` both write back `true`** because they are nonempty.\
Only the update callback converts the value.\
The original value still goes to `modelValue`, so the prop must accept booleans.\
The usual rules still apply to `Boolean?`, other target types and named bindings such as `bindVisible`.

To accept only the boolean `true` as the on state, pass `modelValue` and `onUpdateModelValue` explicitly.\
The callback receives the original payload.

```kotlin
ElSwitch(
    modelValue = enabled,
    onUpdateModelValue = { enabled = it == true },
)
```

For a switch that uses `"on"` and `"off"`, map `modelValue` to the corresponding string and test `it == "on"` in the callback.

## Watch for changes

Pass a property reference or a getter to observe a delegated property.\
Passing `watch(count)` would supply only its current numeric value.

```kotlin
// Import com.IceCreamQAQ.KVUE.watch and register inside the component.
private var count by ref(0)

init {
    watch(::count) { value, old ->
        println("Count changed from $old to $value")
    }
    watch({ count * 2 }) { value, _ ->
        println("Twice the count is $value")
    }
}
```

For local variables, use `watch({ count })`.\
See [watchers and cleanup](../api/runtime.md#watch-delegated-properties) for pausing, stopping and cleaning up requests.
