# Slots

A component can receive default content and named slots in the same block.

```kotlin
AComponent {
    slot("header") {
        text("Header")
    }
    text("Default content")
    slot("footer") {
        text("Footer")
    }
}
```

A call with a body, such as `slot("header") { … }`, supplies content to the child.\
The child places it by calling `slot("header")`, `slot()` and `slot("footer")` in its own `body`.

## Named slots and HTML elements

When a component declares its slot names, KVUE generates a `slots` namespace specific to that component.

```kotlin
AComponent {
    slots.header {
        text("Header")
    }
    text("Default content")
    slots.footer {
        text("Footer")
    }
}
```

`slots.header {}` supplies a slot.\
The imported `header {}` function still renders the HTML element from `com.IceCreamQAQ.KVUE.kvui`.\
The generated API keeps slot names inside `slots` so they cannot shadow DOM functions or components.

Use `@SlotNames` to declare names in Kotlin.

```kotlin
@VueComponent
@SlotNames("header", "footer")
class AComponent : Component() {
    override val body = RenderFun {
        div {
            slot("header")
            slot()
            slot("footer")
        }
    }
}
```

Components inherit names from base classes.\
`@SlotNames` controls which members KVUE generates.\
You can still use `slot("any-name")` explicitly.

An outlet takes no trailing block.\
To pass data to a parent, including a Vue template, call `slot("item", mapOf("row" to row))`.\
The parent slot function receives a plain JavaScript object, or an empty object if you omit the map.

For imported components, KSP and IDEA use TypeScript's `$slots` declarations.\
Use the explicit syntax if no names are available.\
KVUE converts `empty-state` to `slots.emptyState` and adds a `Slot` suffix to resolve naming collisions.

## Scoped slots

The lambda receiver exposes the slot parameters. Read them directly or use `this.property`.\
The receiver extends `RenderGroup`, so you can also call `text()`, `div()` and other components.

```kotlin
ElTableColumn(label = "Name") {
    slots.default {
        text(this.row.name as String)
        text(index.toInt().toString())
    }
}
```

Element Plus supplies `row`, `column` and `$index`.\
KVUE maps `$index` to `index` of type `Double`.\
IDEA offers completion and checks these types before the first build.

KVUE preserves field types for fixed records and generic relationships within one component.\
Narrow `unknown` before use.\
Here `ElTableColumn` and the `ElTable` supplying its rows are separate components, so the importer leaves `row` as `dynamic`.

Inside a nested element or component, Kotlin changes `this` to the new render receiver.\
Save the field first or qualify the outer receiver.

```kotlin
ElTableColumn {
    slots.default {
        val item = row
        div { text(item.name as String) }
        span { text(this@default.index.toInt().toString()) }
    }
}
```

For a scoped default slot, use `slots.default { … }`.\
Plain content forms an implicit default slot with no parameters.\
Choose one form per component call.

### Declare slot parameters in Kotlin

Annotate a nested interface with `@Slot`. Its `val` properties describe the slot parameters.\
You can pass ordinary Kotlin data classes without creating an instance of the interface.

```kotlin
data class Row(val name: String)

@VueComponent
class RowView : Component() {
    @Slot("item")
    interface Item {
        val row: Row
        val index: Int
        val note: String?
    }

    override val body = RenderFun {
        slot("item", mapOf("row" to Row("Kotlin"), "index" to 0, "note" to null))
    }
}

// In the parent render block
RowView {
    slots.item {
        text(row.name) // Typed as Row, with completion and type checking
        text(index.toString())
    }
}
```

`@Slot` also declares the name, so you can omit it from `@SlotNames`.\
Slot declarations can come from a base class.\
Inherited interface properties support concrete substitutions for type parameters.\
Use accessible `val` properties.\
Set `@SlotProp("originalName")` to map a JavaScript field explicitly.\
Names that collide with receiver members get a `Prop` suffix, as in `slotPropsProp`.

Since 0.0.3 a Kotlin `@VueComponent` class can declare type parameters, such as `RowPicker<T : Any>`. Its nested `@Slot` interface repeats the same names in the same order, for example `interface Item<T> { val row: T }`.

Passing an `Array<Book>` to `rows: Array<T>` makes `row` a `Book` in `slots.item { text(row.title) }`. The event callback and methods on a `RowPickerVue.ref<Book>()` handle use the same type. Each call infers its own type argument while sharing one Vue component definition. Handwritten `@JsComponent` interfaces also support generic slots.

The outlet accepts a `Map<String, Any?>`.\
Match its keys and values to the declared interface yourself.\
The interface supplies static types and does not check JavaScript data at runtime.

### Read raw slot data

The explicit `slot("name")` syntax and the node method `.slot("name")` give you a general `SlotScope`.\
Read the original object through `slotProps` or request a specific type through `slotProp<T>("name")`.

```kotlin
AComponent {
    slot("item") {
        text(slotProps.row.name as String)
        val index = slotProp<Int>("index")
        text(index.toString())
    }
}
```

Every invocation gets a fresh receiver, including repeated calls to the same slot, loops and reactive updates.\
You can pass an existing `RenderFun` directly.\
Finish adding nodes before the callback returns.

The importer reads `$slots`, function component contexts, `__ctx.slots` on generic single-file components and compatible JSDoc signatures.\
For dynamic JavaScript slots without declarations, use the raw parameters.

## Execution order and placement

The KVUE compiler plugin separates named slots from ordinary content.\
It registers the named slots when the component node is created.\
Each slot renders only when the child calls it.\
Ordinary statements and local variables belong to the default slot and run only if the child invokes that slot.

- Put `slot(...) {}` and `slots.name {}` directly inside the component content block.\
  Declaring them inside a nested `div {}` is a compile error.
- A named slot cannot capture a variable declared in the default content.\
  Place shared values before the component call or define them separately within each slot.
- Use explicit `slot("default") {}` or ordinary default content, never both.

IDEA and the compiler check placement and local captures.\
For example, declare a shared title outside the call.

```kotlin
val title = "Title"
AComponent {
    slots.header { text(title) }
    text(title)
}
```

Conditions, loops, nested components and two-way bindings work inside slots. In `0.0.3`, choose the block before the call to supply a named slot conditionally.

```kotlin
val actions: RenderFun? = if (canSave) RenderFun { button("Save") } else null
val form = RenderFun { text("Form") }
AComponent {
    slots.header(actions)
    render(form)
    slots.footer { text("Footer") }
}
```

`slots.header(null)` omits the slot. `slots.header(RenderFun {})` registers a slot with empty content. The child can tell whether the slot exists. Both can trigger the outlet's fallback. The block runs when the child renders the slot.

If the name is only known at runtime, configure the returned node.

```kotlin
AComponent {
    text("Default content")
}.apply {
    if (showHeader) {
        slot("header") { text("Optional header") }
    }
}
```

## Configure and reuse content

`render(form)` appends the block's output to the current render group. Passing `null` adds no nodes. To forward a typed row slot, import `com.IceCreamQAQ.KVUE.vdom.renderSlot` and call `renderSlot(rowContent)` within the slot. It retains the row, index and callbacks. KMP and KJS share the [row and panel example](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/src/shared/PickerProbe.kt).

Registering slots on a node preserves its concrete type.

```kotlin
AComponent()
    .slot("header") { text("Header") }
    .slot("footer") { text("Footer") }
    .style { this["padding"] = "12px" }
```

Multiple registrations for the same name append content in registration order.\
You can continue chaining event handlers when the component declares those events.

The trailing block has type `ComponentContent<AComponentVue.Content>`.\
Its receiver extends `RenderGroup` and supplies the component's `slots`.\
Nesting helper types inside `AComponentVue` avoids collisions with library components named `XxxContent`.\
Import `com.IceCreamQAQ.KVUE.vdom.asComponentContent` to reuse a standalone `RenderFun`.

```kotlin
val reusable = RenderFun { text("Reusable content") }
AComponent(content = reusable.asComponentContent())
```

When upgrading, keep the KVUE artifacts on the same version in KMP, or update `@icecreamqaq/kvue` and its compatible kjs toolchain in KJS. Rebuild generated interfaces and check the [IDE plugin for your project](./ide-and-build.md#ide-support-for-both-stacks).

## Fallback content

Use the named `fallback` parameter on an outlet in the component's `body`.

```kotlin
slot("header", fallback = RenderFun { text("Default title") })
slot("item", props = mapOf("row" to row), fallback = RenderFun { text("No items") })
```

The fallback runs if the slot is missing, returns an empty array or contains only comments and empty fragments.\
An empty text node still counts as content.\
A supplied slot receives `props` and updates through Vue's dependency tracking.

The named parameter distinguishes an outlet from `slot("header") { … }`, which provides content to a child and follows the placement rules above.
