<script setup>
import InstallCommands from '../../.vitepress/theme/InstallCommands.vue'
</script>

# Run KVUE with KJS and Vite

Use `@evil-kt/kjs` to compile Kotlin in a Vue 3 project. The `@icecreamqaq/kvue` package includes the runtime, KVUI, the KSP processor, the compiler plugin and editor support.

Use Node.js 22.14 or later. This example uses [KVUE 0.0.3](https://www.npmjs.com/package/@icecreamqaq/kvue/v/0.0.3) and [kjs 0.0.7](https://www.npmjs.com/package/@evil-kt/kjs/v/0.0.7) on Node.js 24. kjs downloads the Java runtime and Kotlin compiler on first use. The app runs without Gradle.

## Install in your own project

Choose your package manager. If Vue, TypeScript and Vite are already configured, clear the checkbox to install just kjs and KVUE. In an empty directory, create a `src` directory and a `package.json` containing `{"name":"counter","private":true,"type":"module"}` first.

<InstallCommands with-vite />

## Configure the browser environment and Vite plugins

KVUE `0.0.3` requires kjs `0.0.7` or later. Create or edit `kotlin.json` in the project root and select the browser platform to enable DOM declarations. kjs discovers KVUE from the app's dependencies.

```json [kotlin.json]
{
  "name": "counter",
  "platform": "browser"
}
```

Use `kotlinJs()` for Kotlin sources and `vue()` for Vue single-file components. If you already use the Vue plugin, keep a single instance.

```ts [vite.config.ts]
import { defineConfig } from "vite"
import { kotlinJs } from "@evil-kt/kjs/vite"
import vue from "@vitejs/plugin-vue"

export default defineConfig({
  plugins: [kotlinJs(), vue()]
})
```

## Mount the counter

Save this [counter](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/docs/examples/src/jsMain/kotlin/Counter.kt) as `src/Counter.kt`. KSP generates the same `CounterVue` as in [the KMP example](./components.md#define-the-counter).

<<< ../../examples/src/jsMain/kotlin/Counter.kt

Export the underlying Vue component from a separate Kotlin entry file.

```kotlin [src/Entry.kt]
@file:OptIn(kotlin.js.ExperimentalJsExport::class)

package demo

@JsExport
fun counterRoot(): dynamic = CounterVue.definition.vue
```

Import the function in your Vite entry point. If your application already mounts a Vue root, use the result of `counterRoot()` as a child component. The minimal example's `dynamic` return type becomes `any` in TypeScript. See the [component export example](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3/kjs/demo/exports) to supply prop and slot types to Vue callers.

```ts [src/main.ts]
import { createApp } from "vue"
import { counterRoot } from "./Entry.kt"

createApp(counterRoot()).mount("#app")
```

```html [index.html]
<!doctype html>
<html lang="en">
  <head><meta charset="utf-8"><title>KVUE counter</title></head>
  <body>
    <div id="app"></div>
    <script type="module" src="/src/main.ts"></script>
  </body>
</html>
```

Check types and start the dev server from the project root. Click `+` or `−` to verify that the count changes. Keeping exports and components in separate files helps preserve parent state when a child component reloads.

| Package manager | Type check | Dev server | Production build |
| --- | --- | --- | --- |
| npm | `npx kjs check` | `npx vite` | `npx vite build` |
| Yarn | `yarn kjs check` | `yarn vite` | `yarn vite build` |
| pnpm | `pnpm exec kjs check` | `pnpm exec vite` | `pnpm exec vite build` |
| Bun | `bun run kjs check` | `bun run vite` | `bun run vite build` |

## Import Vue components

**Local `.vue` files** declare their types with `<script setup lang="ts">`. The demo imports [ShelfGrid.vue](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/src/components/ShelfGrid.vue) using a path relative to `src`.

```kotlin
import `components/ShelfGrid.vue`.default as ShelfGrid
```

See [App.kt](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/src/App.kt) for the selected row and slot content passed through `modelValue`, `onUpdateModelValue` and `slotItem`.

**Vue components from npm** support direct imports. To try the sample package, copy the [controls directory](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3/kjs/demo/npm/controls) to the project root and run `npm install ./controls`. Its package name is `sample-controls`. Its TypeScript declarations supply prop and event types without a `kvue.components.json` file.

```kotlin
import npm.`sample-controls`.Action as ActionButton

// Inside RenderFun
ActionButton(label = "Save", onClick = { println(it) })
```

Pass optional props directly. Omitting the argument leaves the key out. Explicit `null` keeps the key and requires a nullable prop. For Gradle, use the [KMP import guide](../vue-js-components.md#add-an-npm-package).

## Editor support

Install the [kjs IDEA plugin](https://github.com/evil-kt/kjs/releases) matching your CLI and open the app directory containing `kotlin.json`. CLI `0.0.7` needs plugin `0.0.7` or a later compatible version. If you also work on KMP modules, you can keep the KVUE plugin enabled. See [IDE support for both stacks](../ide-and-build.md#ide-support-for-both-stacks).

## Run the repository demo

To try the full bookshelf app, start at the root of the [KVUE checkout](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3) with JDK 21. The [demo project](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/package.json) installs a local archive from `build/dual/npm`, so build the framework first.

```sh
./gradlew packKjs
cd kjs/demo/app
npm install
npm run dev
```

Open the URL printed by Vite. Click `Vue/28/Kotlin` to change the state from `Kotlin:13:ready` to `Vue:29:Vue`. Visit `/?matrix` on the same server to compare Kotlin objects, `jso` records and JavaScript records in Element Plus tables.
