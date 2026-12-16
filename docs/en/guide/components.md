<script setup>
import LiveDemo from '../../.vitepress/theme/LiveDemo.vue'
</script>

# Write a component

A KVUE component is a Kotlin class that extends `Component`.\
Annotate it with `@VueComponent` and describe its content in a `RenderFun`.\
Click either button to update the counter.

<LiveDemo :names="['Counter']" />

## Define the counter

Save this file as `src/jsMain/kotlin/demo/Counter.kt`.\
This is the source of the example above, including its imports.

<<< ../../examples/src/jsMain/kotlin/Counter.kt

The counter uses the [text shorthand](../api/kvui.md#pass-text-directly) in KVUI `0.0.2`.\
If you use `0.0.1` from the quick start, replace the counter's `body` with this version.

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

Create `Main.kt` in the same package. KSP generates `CounterVue` from `Counter`.\
Its `definition` is a reusable Vue component definition.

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

To mount the parent, change `CounterVue.definition` to `AppVue.definition` in `main()`.

## Generated declarations

| Declaration | Purpose |
| --- | --- |
| `CounterVue.definition` | Register or mount the component. |
| `RenderGroup.Counter(...)` | Add a child in a render scope. |
| `CounterNode` | Chain event, style and reference calls. |
| `CounterVue.ref()` | Hold a reference to the component's exposed instance. |
| `CounterVue.Content` and `CounterVue.Slots` | Supply slot content at the call site. |

Use a concrete top-level `public` or `internal` class with no type parameters.\
It must be possible to construct it with no arguments.\
If the editor cannot resolve `CounterVue`, sync Gradle.\
Without the KVUE IDEA plugin, run `./gradlew compileKotlinJs` once to generate the declarations.
