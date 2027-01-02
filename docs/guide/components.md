<script setup>
import LiveDemo from '../.vitepress/theme/LiveDemo.vue'
</script>

# 编写组件

一个 KVUE 组件是继承 `Component` 的 Kotlin 类。\
用 `@VueComponent` 标记它，再用 `RenderFun` 描述要渲染的内容。\
下面的计数器只有一个状态，每次点击都会更新中间的数字。

<LiveDemo :names="['Counter']" />

## 组件源码

两种工程共用同一个文件，包括包名和导入声明。KMP 放在 `src/jsMain/kotlin/demo/Counter.kt`，KJS 放在 `src/Counter.kt`。

<<< ../examples/src/jsMain/kotlin/Counter.kt

上面的计数器使用 KVUI 从 `0.0.2` 起支持的[文本简写](../api/kvui.md#直接传入文本)。\
如果你的工程仍使用 `0.0.1`，请把计数器的 `body` 换成下面的写法。

```kotlin
override val body = RenderFun {
    button(onClick = { count-- }) { text("−") }
    span { text("$count") }
    button(onClick = { count++ }) { text("+") }
}
```

`ref(0)` 保存初始值，`by` 让你像读写普通 Kotlin 属性一样操作它。\
每个被挂载的组件都有独立状态。\
渲染时读取 `count` 会让 Vue 跟踪依赖，所以无需自己刷新 DOM。

## 挂载组件

KSP 根据 `Counter` 生成 `CounterVue`。**KJS + Vite** 通过 `CounterVue.definition.vue` 取得 Vue 组件对象，按 [Vite 入口示例](./kjs.md#挂载计数器)挂载。

**KMP + Gradle** 在相同的包下创建 `Main.kt`，把 `CounterVue.definition` 交给 KVUE 的 `createApp`。

```kotlin [src/jsMain/kotlin/demo/Main.kt]
package demo

import com.IceCreamQAQ.KVUE.createApp

fun main() {
    createApp(CounterVue.definition).mount("#app")
}
```

在 `src/jsMain/resources/index.html` 提供挂载点。\
脚本名来自[快速开始](./start.md#在已有工程里使用)的 `outputFileName` 配置。

```html [src/jsMain/resources/index.html]
<!doctype html>
<html lang="zh-CN">
  <head>
    <meta charset="UTF-8">
    <title>KVUE 计数器</title>
  </head>
  <body>
    <div id="app"></div>
    <script src="app.js"></script>
  </body>
</html>
```

在项目根目录运行 `./gradlew jsBrowserDevelopmentRun --continuous`，按终端打印的地址打开应用。\
纯手动配置的工程可能使用不同端口。

## 在其他组件中使用

在另一个组件的 `RenderFun` 作用域中连续调用两次 `Counter()`。\
这里的调用会解析为生成的渲染函数。\
点第一个计数器，第二个的数字会保持不变。

```kotlin
@VueComponent
class App : Component() {
    override val body = RenderFun {
        div { Counter() }
        div { Counter() }
    }
}
```

将入口的 `CounterVue.definition` 改为 `AppVue.definition` 即可挂载父组件。KJS 的导出函数对应返回 `AppVue.definition.vue`。

## 编译后有哪些接口

| 生成接口 | 用途 |
| --- | --- |
| `CounterVue.definition` | 注册或挂载组件 |
| `RenderGroup.Counter(...)` | 在渲染作用域里添加子组件 |
| `CounterNode` | 链式配置事件、样式和引用 |
| `CounterVue.ref()` | 持有组件公开实例的引用 |
| `CounterVue.Content` 和 `CounterVue.Slots` | 在调用处编写插槽内容 |

组件须为可无参构造的 `public` 或 `internal` 顶层非抽象类。从 `0.0.3` 起，组件可以声明类型参数，例如 `RowPicker<T : Any>`。属性、事件、公开方法和[作用域插槽](../slots.md#kotlin-组件声明)可以共享同一个 `T`。

若 IDEA 未显示 `CounterVue`，KMP 工程先同步 Gradle，未安装 KVUE 插件时运行 `./gradlew compileKotlinJs`。KJS 工程检查 kjs 插件的浏览器环境并运行 `npx kjs check`。
