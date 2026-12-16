# Directives and Vue built-ins

These APIs use the project's Vue 3.5.44 dependency.\
Import `com.IceCreamQAQ.KVUE.*`, `com.IceCreamQAQ.KVUE.vdom.*` and, for HTML elements, `com.IceCreamQAQ.KVUE.kvui.*`.\
Built-ins return nodes and run their content when Vue requests it.\
They need no `@JsComponent` declarations or import configuration.

## Single roots and fragments

KVUE returns the single node in a component's `body` directly.\
An empty body returns a comment. Multiple roots produce a fragment.\
A single root lets `v-show`, custom directives and `TransitionGroup` animations find the underlying element.\
Fallthrough attributes and filtering of `update:prop` listeners still apply.

Changing the number of roots can cause Vue to remount the subtree.\
Wrap siblings in a `Fragment` to preserve the editor instance as panels appear and disappear.

```kotlin
override val body = RenderFun {
    Fragment {
        if (showExtra) ExtraPanel(key = "extra")
        Editor(key = "editor")
    }
}
```

A fragment adds no DOM element. It accepts a `key` and can group list entries.\
Apply directives and transitions to a concrete child element or a single-root component.\
If you relied on the implicit fragment in earlier KVUE versions, use the explicit wrapper here.

## Visibility and custom directives

```kotlin
// Vue v-show preserves the DOM, component state and references while hidden.
Counter().show(visible).onChanged { count = it }.ref(counter)
```

`show(false)` sets `display: none` and restores the previous display value when the node becomes visible.\
On a multi-root component, apply it to a specific element inside.

Create a custom directive at module scope or during component initialization so each render reuses the definition.

```kotlin
private val labelDirective = directive<String> {
    mounted = { element, binding, _, _ ->
        element.setAttribute("aria-label", binding.value)
    }
    updated = { element, binding, _, _ ->
        element.setAttribute("aria-label", binding.value)
    }
}

override val body = RenderFun {
    button { text("Save") }
        .directive(labelDirective, label, argument = "save", modifiers = mapOf("exact" to true))
        .show(visible)
}
```

Directives support `created`, `beforeMount`, `mounted`, `beforeUpdate`, `updated`, `beforeUnmount`, `unmounted` and `deep`.\
Each hook receives a DOM `Element`, a typed `DirectiveBinding<T>`, the current VNode and an optional previous VNode.

The binding contains `value`, `oldValue`, `argument`, `modifiers` and `instance`.\
The initial `oldValue` is null.\
For a directive without a value, declare `directive<Unit> { … }` and attach it with `.directive(focusDirective)`.

Both `.directive(...)` and `.show(...)` retain the generated node type for chaining events, styles and instance references.\
Register globally with `app.directive("label", labelDirective)`.\
Use `asVueDirective()` for JavaScript interop.\
Node methods also accept a native `com.IceCreamQAQ.KVUE.vue.Directive`.

## Transition and TransitionGroup

```kotlin
Transition(name = "fade", mode = TransitionMode.OutIn) {
    if (visible) Counter(key = "counter")
}

TransitionGroup(name = "list", tag = "ul", moveClass = "list-move") {
    rows.forEach { row ->
        RowItem(row = row, key = row.id)
    }
}
```

Give `Transition` one element or single-root component.\
In `TransitionGroup`, give every item a stable, unique key.\
Define the CSS in your application stylesheet.

Both accept `appear`, `css`, `type`, `TransitionDuration(enter, leave)`, `TransitionClasses` and `TransitionHooks`.\
`Transition` also accepts `mode` and `persisted`.\
`TransitionGroup` adds `tag` and `moveClass`.

```kotlin
Transition(
    css = false,
    hooks = TransitionHooks(
        onEnter = { element, done ->
            // Call done() when the animation finishes.
            done()
        },
        onLeave = { element, done -> done() },
    ),
) { Counter() }
```

Hooks cover the before, active, after and cancelled phases for enter, leave and appear.\
Call `done()` when an animation finishes if the hook receives it.\
For `show`, set `persisted = true` explicitly.

```kotlin
Transition(name = "fade", persisted = true) {
    Counter().show(visible)
}
```

## KeepAlive and dynamic components

```kotlin
// Use a shallow ref to switch definitions without wrapping them in deep proxies.
private var active by shallowRef<VueComponentType>(EditorVue.definition)

override val body = RenderFun {
    KeepAlive(
        include = KeepAliveFilter.names("Editor", "Preview"),
        max = 5,
    ) {
        component(active)
    }
}
```

For `include` and `exclude`, use `KeepAliveFilter.names(...)`, JavaScript regular expressions such as `KeepAliveFilter.pattern("^Editor", "i")`, or combine filters with `KeepAliveFilter.anyOf(...)`.\
Vue matches the component name.\
A positive `max` sets the least-recently-used eviction limit.\
Use `onActivated` and `onDeactivated` for lifecycle hooks.

`component(definition, props = mapOf(...), key = ...)` renders a Kotlin, imported or async component and preserves null prop values.\
`component("RegisteredName")` resolves a registered name in the current render context or renders a native tag.\
Default content and explicit `slot("name") { … }` follow the usual [slot rules](./slots.md).

## Teleport

```kotlin
Teleport(to = "#dialogs", disabled = inline, defer = true) {
    DialogContent()
}
```

`to` accepts a CSS selector or DOM `Element`.\
Toggling `disabled` preserves child identity.\
With `defer`, the target can appear later in the same mount or update cycle. It must exist by the end of that cycle.\
Vue cleans up the content on unmount.

## Suspense and async components

```kotlin
// Create the definition once outside the render function. The loader returns a Promise<VueComponentType>.
private val asyncPanel = defineAsyncComponent(
    AsyncComponentOptions(delay = 200, timeout = 10_000),
) {
    loadPanelDefinition()
}

override val body = RenderFun {
    Suspense(timeout = 0, onResolve = { println("Loaded") }) {
        component(asyncPanel)
        slots.fallback { p { text("Loading…") } }
    }
}
```

You can use `slots.default { … }` in place of ordinary content.\
Supply one direct child each for the default and fallback slots.

`Suspense` follows Vue's experimental behavior.\
It supports `timeout`, `suspensible`, `onPending`, `onResolve` and `onFallback`.\
It tracks async component dependencies.\
Requests you start independently in a Kotlin component do not suspend rendering automatically.

`AsyncComponentOptions` accepts `loadingComponent`, `errorComponent`, `delay`, `timeout`, `suspensible` and `onError(error, retry, fail, attempts)`.\
A surrounding `Suspense` controls the loading state by default.\
Set `suspensible = false` to use the component's own loading and error states.\
For arbitrary JavaScript loaders or options, use `com.IceCreamQAQ.KVUE.vue.defineAsyncComponent`.

## Verify behavior

Run `./gradlew :kvue-runtime:jsBrowserTest :kvui:jsBrowserTest`.\
The browser tests cover directive lifecycles and deep tracking, visibility and references, transition hooks and cancellation, list moves, fragment identity, deferred teleport targets, instance caching and eviction, suspense events, async retries and dynamic components.

See Vue's guides to [custom directives](https://vuejs.org/guide/reusability/custom-directives.html), [built-in components](https://vuejs.org/api/built-in-components.html) and [async components](https://vuejs.org/guide/components/async.html).
