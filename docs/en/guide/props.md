# Props and events

A parent supplies data through props. A child sends events back to its parent.\
This save button receives a label and emits the label when clicked.

## Input props

```kotlin [SaveButton.kt]
package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.*
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
class SaveButton : Component() {
    @Prop
    private val label by property("Save")

    @Emit
    private val saved: (String) -> Unit by event()

    override val body = RenderFun {
        button(onClick = { saved(label) }) { text(label) }
    }
}
```

Each instance evaluates the default in `property("Save")`.\
If you use `property()` without a default, mark the prop as required.

| Declaration | Behavior at the call site |
| --- | --- |
| `@Prop(required = true)` | Supply the prop directly or through the corresponding two-way binding. |
| Optional, non-nullable prop | Omitting it or passing `null` selects the default. |
| Optional, nullable prop | Omitting it selects the default. Use `provided(null)` to pass an explicit null. |

## Event handlers

The `saved` event generates an `onSaved` parameter and a chainable method with the same name. Either form works.

```kotlin
SaveButton(label = "Save draft", onSaved = { label -> println(label) })
SaveButton().onSaved { label -> println(label) }
```

If you use both forms, the parameter callback runs first.\
Chained callbacks run in the order you added them.\
A node registers the same function reference only once per event.

## Expose a component instance

A parent can call methods that the child explicitly marks with `@Expose`.\
Add this method to the [counter](./components.md) and import `com.IceCreamQAQ.KVUE.annotation.Expose`.

```kotlin
@Expose
fun reset() { count = 0 }
```

Create the reference once when the parent initializes. Attach it when rendering the child.\
The instance becomes available after mounting and returns to `null` when the child unmounts.

```kotlin
private val child = CounterVue.ref()

override val body = RenderFun {
    div {
        Counter().ref(child)
        button(onClick = { child.value?.reset() }) { text("Reset") }
    }
}
```

Exposed methods currently cannot use type parameters, `suspend`, extension receivers, default arguments or `vararg`.\
For a complex operation, expose a wrapper with a simple signature.\
See [component references and chained events](../api/runtime.md#events-styles-and-component-references).
