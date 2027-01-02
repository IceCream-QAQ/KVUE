<script setup>
import InstallCommands from '../.vitepress/theme/InstallCommands.vue'
</script>

# 用 KJS 和 Vite 运行 KVUE

在 Vue 3 项目中，用 `@evil-kt/kjs` 编译 Kotlin 代码。`@icecreamqaq/kvue` 包含运行库、KVUI、KSP 处理器、编译器插件和编辑器适配器。

准备 Node.js 22.14+。以下示例在 Node.js 24 上使用 [KVUE 0.0.3](https://www.npmjs.com/package/@icecreamqaq/kvue/v/0.0.3) 和 [kjs 0.0.7](https://www.npmjs.com/package/@evil-kt/kjs/v/0.0.7)。kjs 首次运行会下载所需的 Java 运行环境和 Kotlin 编译器，应用无需安装 Gradle。

## 在自己的项目中安装

选择项目使用的包管理器。已有 Vue、TypeScript 和 Vite 配置时，取消下方勾选就能只安装 kjs 和 KVUE。从空目录开始时，先创建 `src` 目录和内容为 `{"name":"counter","private":true,"type":"module"}` 的 `package.json`。

<InstallCommands with-vite />

## 配置浏览器环境和 Vite 插件

KVUE `0.0.3` 要求 kjs 至少为 `0.0.7`。在项目根目录创建或修改 `kotlin.json`，将 `platform` 设为 `browser` 以启用 DOM 声明。kjs 会从项目依赖中发现 KVUE。

```json [kotlin.json]
{
  "name": "counter",
  "platform": "browser"
}
```

让 `kotlinJs()` 处理 Kotlin 源码，`vue()` 处理 Vue 单文件组件。已有 Vue 插件时保留一份即可。

```ts [vite.config.ts]
import { defineConfig } from "vite"
import { kotlinJs } from "@evil-kt/kjs/vite"
import vue from "@vitejs/plugin-vue"

export default defineConfig({
  plugins: [kotlinJs(), vue()]
})
```

## 挂载计数器

把下面的[计数器](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/docs/examples/src/jsMain/kotlin/Counter.kt)保存为 `src/Counter.kt`。和 [KMP 版本](./components.md#组件源码)一样，KSP 会生成 `CounterVue`。

<<< ../examples/src/jsMain/kotlin/Counter.kt

另建一个入口文件，向 JavaScript 导出 Vue 能直接使用的组件对象。

```kotlin [src/Entry.kt]
@file:OptIn(kotlin.js.ExperimentalJsExport::class)

package demo

@JsExport
fun counterRoot(): dynamic = CounterVue.definition.vue
```

在 Vite 入口导入这个函数。如果应用已经挂载，可以把 `counterRoot()` 的返回值当作子组件使用。这个最小示例的 `dynamic` 在 TypeScript 中对应 `any`。要向 Vue 调用方提供属性和插槽类型，参见[组件导出示例](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3/kjs/demo/exports)。

```ts [src/main.ts]
import { createApp } from "vue"
import { counterRoot } from "./Entry.kt"

createApp(counterRoot()).mount("#app")
```

```html [index.html]
<!doctype html>
<html lang="zh-CN">
  <head><meta charset="utf-8"><title>KVUE 计数器</title></head>
  <body>
    <div id="app"></div>
    <script type="module" src="/src/main.ts"></script>
  </body>
</html>
```

在项目根目录检查类型并启动开发服务器。点按 `+` 或 `−`，确认计数变化。把导出函数和组件分开，修改子组件时更容易保留父组件状态。

| 包管理器 | 类型检查 | 开发服务器 | 生产打包 |
| --- | --- | --- | --- |
| npm | `npx kjs check` | `npx vite` | `npx vite build` |
| Yarn | `yarn kjs check` | `yarn vite` | `yarn vite build` |
| pnpm | `pnpm exec kjs check` | `pnpm exec vite` | `pnpm exec vite build` |
| Bun | `bun run kjs check` | `bun run vite` | `bun run vite build` |

## 导入 Vue 组件

**本地 `.vue` 文件**使用 `<script setup lang="ts">` 声明类型。仓库示例按相对 `src` 的路径导入 [ShelfGrid.vue](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/src/components/ShelfGrid.vue)。

```kotlin
import `components/ShelfGrid.vue`.default as ShelfGrid
```

[App.kt](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/src/App.kt) 展示了如何通过 `modelValue`、`onUpdateModelValue` 和 `slotItem` 传递选中行和插槽内容。

**npm 组件**可以从 `npm` 包直接导入。要试用仓库的示例包，将 [controls 目录](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3/kjs/demo/npm/controls)复制到项目根目录，执行 `npm install ./controls`。该包名为 `sample-controls`，组件的 TypeScript 声明提供属性和事件类型。无需创建 `kvue.components.json`。

```kotlin
import npm.`sample-controls`.Action as ActionButton

// 在 RenderFun 内
ActionButton(label = "保存", onClick = { println(it) })
```

直接调用时，可选属性按值传入。省略实参会省略键，显式传 `null` 则保留键，且属性须可空。使用 Gradle 时请按 [KMP 导入指南](../vue-js-components.md#接入一个-npm-组件库)配置。

## 编辑器支持

安装与 CLI 匹配的 [kjs IDEA 插件](https://github.com/evil-kt/kjs/releases)，打开包含 `kotlin.json` 的应用目录。CLI `0.0.7` 需要 `0.0.7` 或更高的兼容插件。若同时开发 KMP 模块，可以保留 KVUE 插件，详见[两种工程的 IDE 支持](../ide-and-build.md#两种工程的-ide-支持)。

## 运行仓库示例

要运行完整的书架示例，在 [KVUE 源码](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3)根目录用 JDK 21 执行以下命令。这个[示例工程](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/package.json)从 `build/dual/npm` 安装本地归档，因此需要先构建框架。

```sh
./gradlew packKjs
cd kjs/demo/app
npm install
npm run dev
```

打开 Vite 输出的地址，点击 `Vue/28/Kotlin` 按钮，页面状态会从 `Kotlin:13:ready` 变为 `Vue:29:Vue`。访问同一站点的 `/?matrix`，可以对照 Kotlin 对象、`jso` 和 JS 记录在 Element Plus 表格里的行为。
