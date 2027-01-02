<script setup>
import LiveDemo from '../../.vitepress/theme/LiveDemo.vue'
</script>

# Write a component

A KVUE component is a Kotlin class that extends `Component`.\
Annotate it with `@VueComponent` and describe its content in a `RenderFun`.\
Click either button to update the counter.

<LiveDemo :names="['Counter']" />

## Define the counter

Both projects use the same source, package and imports. Save the file as `src/jsMain/kotlin/demo/Counter.kt` for KMP or `src/Counter.kt` for KJS.

<<< ../../examples/src/jsMain/kotlin/Counter.kt

The counter uses the [text shorthand](../api/kvui.md#pass-text-directly) introduced in KVUI `0.0.2`.\
If your project still uses `0.0.1`, replace the counter's `body` with this version.

```kotlin
override val body = RenderFun {
    button(onClick = { count-- }) { text("−") }
    span { text("$count") }
    button(onClick = { count++ }) { text("+") }
}
```

`ref(0)` stores the initial value.\
Kotlin's `by` delegation lets you read and assign `count` like any other property.\
Each mounted counter has its own state.\
Vue tracks the read during rendering and updates the DOM when a click changes the value.

## Mount the app

KSP generates `CounterVue` from `Counter`. For **KJS with Vite**, export the Vue component object from `CounterVue.definition.vue` and follow the [Vite entry point example](./kjs.md#mount-the-counter).

For **KMP with Gradle**, create `Main.kt` in the same package and pass `CounterVue.definition` to KVUE's `createApp`.

```kotlin [src/jsMain/kotlin/demo/Main.kt]
package demo

import com.IceCreamQAQ.KVUE.createApp

fun main() {
    createApp(CounterVue.definition).mount("#app")
}
```

Give Vue a mount point in `src/jsMain/resources/index.html`.\
The script name matches the `outputFileName` from [Quick start](./start.md#add-kvue-to-an-existing-project).

```html [src/jsMain/resources/index.html]
<!doctype html>
<html lang="en">
  <head>
    <meta charset="utf-8">
    <title>KVUE counter</title>
  </head>
  <body>
    <div id="app"></div>
    <script src="app.js"></script>
  </body>
</html>
```

Run `./gradlew jsBrowserDevelopmentRun --continuous` from your project root.\
Open the URL in the terminal. The port depends on the project's dev server settings.

## Render a child component

Call `Counter()` twice inside the parent render function.\
Each call resolves to a generated rendering function.\
Increment the first counter and the second keeps its own value.

```kotlin
@VueComponent
class App : Component() {
    override val body = RenderFun {
        div { Counter() }
        div { Counter() }
    }
}
```

To mount the parent, use `AppVue.definition` in `main()` for KMP or return `AppVue.definition.vue` from your KJS export.

## Generated declarations

| Declaration | Purpose |
| --- | --- |
| `CounterVue.definition` | Register or mount the component. |
| `RenderGroup.Counter(...)` | Add a child in a render scope. |
| `CounterNode` | Chain event, style and reference calls. |
| `CounterVue.ref()` | Hold a reference to the component's exposed instance. |
| `CounterVue.Content` and `CounterVue.Slots` | Supply slot content at the call site. |

Use a concrete top-level `public` or `internal` class that can be constructed without arguments. Since `0.0.3`, components can declare type parameters, as in `RowPicker<T : Any>`. Props, events, exposed methods and [scoped slots](../slots.md#declare-slot-parameters-in-kotlin) can all use the same `T`.

If IDEA cannot resolve `CounterVue` in a KMP project, sync Gradle. Without the KVUE IDEA plugin, run `./gradlew compileKotlinJs` once. In a KJS project, check the browser environment in the kjs plugin and run `npx kjs check`.
