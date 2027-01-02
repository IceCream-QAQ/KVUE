---
title: API reference
description: Find KVUE and KVUI functions by task and look up their full Kotlin signatures in Dokka.
---

<script setup>
import { withBase } from 'vitepress'
</script>

# API reference

[KMP](../guide/start.md) uses the Maven group `com.icecreamqaq.kvue`. [KJS](../guide/kjs.md) uses the npm package `@icecreamqaq/kvue`. Kotlin imports start with `com.IceCreamQAQ.KVUE` in both.\
Use the tables to find an API by task, or open the generated Dokka reference for signatures and overloads.

<div class="kv-reference">
  <a :href="withBase('/dokka/kvue-runtime/index.html')" target="_blank" rel="noopener"><strong>kvue-runtime</strong><span>Components, reactivity and Vue interop</span></a>
  <a :href="withBase('/dokka/kvui/index.html')" target="_blank" rel="noopener"><strong>kvui</strong><span>HTML tags, attributes and DOM events</span></a>
</div>

## Components

| API | Use it to |
| --- | --- |
| [`@VueComponent`](../guide/components.md) | Generate a component definition and a render function from a Kotlin class. |
| [`@Prop`, `property`](../guide/props.md#input-props) | Declare inputs, defaults and required props. |
| [`@Emit`, `event`](../guide/props.md#event-handlers) | Emit typed events to a parent component. |
| [`@Expose`, `ComponentRef`](../guide/props.md#expose-a-component-instance) | Call a child's public methods through a reference. |
| [`@SlotNames`, `@Slot`](../slots.md) | Declare named and scoped slots. |
| [`RenderFun`, `createApp`](../guide/components.md#mount-the-app) | Describe the component tree and mount an app. |

## State and lifecycle

| API | Use it to |
| --- | --- |
| [`ref`, `computed`, `shallowRef`](./runtime.md#ref-and-computed) | Store state and derive values. |
| [`watch`, `watchEffect`, `watchMany`](./runtime.md#watch-delegated-properties) | React to changes and clean up effects. |
| [`provide`, `inject`, `onMounted`](./runtime.md#lifecycle-injection-and-scopes) | Share dependencies and run lifecycle hooks. |
| [`effectScope`, `onScopeDispose`](./runtime.md#lifecycle-injection-and-scopes) | Group and stop effects. |
| [`asVueRef`, `isRef`](./runtime.md#vue-refs-in-kmp-and-kjs) | Pass native refs to JavaScript and compare the KMP and KJS representations. |
| [`nativeRef`, `nativeRefs`, `nativeReadonlyRefs`](./runtime.md#property-refs-for-js-objects) | Read and write JS object fields through property refs or get a read-only view. |

## Rendering and forms

| API | Use it to |
| --- | --- |
| [`div`, `input`, `button`, `text`](./kvui.md#render-html) | Create HTML elements and text nodes. |
| [`p("Body")`, `span(content = ...)`](./kvui.md#pass-text-directly) | Pass text directly in 0.0.2 and later. Set the element ID with `id =`. |
| [`css`, `style`](./runtime.md#events-styles-and-component-references) | Chain class names and inline styles. |
| [`vModel`, `bindModelValue`](./kvui.md#native-form-bindings) | Bind form values and apply modifiers. |
| [`Fragment`, `show`, `directive`](../directives-and-builtins.md) | Group nodes, toggle visibility and apply directives. |
| [`Transition`, `KeepAlive`, `Teleport`](../directives-and-builtins.md) | Animate, cache component instances or render in a different container. |
| [`defineAsyncComponent`, `Suspense`](../directives-and-builtins.md#suspense-and-async-components) | Load components asynchronously and display fallback content. |
