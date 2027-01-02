# 在 Vue 单文件组件里写 Kotlin

这个实验需要本分支构建的 KVUE npm 包，已发布的 0.0.3 尚未包含 Vite 入口。示例使用 kjs 0.0.7、Vue 3.5.44、Vite 8.4.4 和 @vitejs/plugin-vue 6.1.2。

在 KVUE 仓库根目录运行以下命令。

```sh
./gradlew packKjs
cd kjs/demo/sfc
npm install
npm test
npm run dev
```

页面上的两个计数器各自保存状态。其中一个由 [App.vue](src/App.vue) 直接引入，另一个经过 [Bridge.kt](src/Bridge.kt) 再传回 Vue。书名列表可以筛选和选择。

## 在已有的 kjs 应用里启用

安装本地构建的 `build/dual/npm/icecreamqaq-kvue-*.tgz`。在 [kotlin.json](kotlin.json) 中使用浏览器环境，在 [Vite 配置](vite.config.mjs) 中将 `kvueSfc()` 放在 `kotlinJs()` 和 `vue()` 前面。

```js
import { kvueSfc } from "@icecreamqaq/kvue/vite"
import { kotlinJs } from "@evil-kt/kjs/vite"
import vue from "@vitejs/plugin-vue"

export default { plugins: [kvueSfc(), kotlinJs(), vue()] }
```

已有的 JS 和 TS 组件继续由 Vue 处理。`kotlin` 与 `kjs` 表示同一种脚本语言。默认模板表达式也用 Kotlin 编译。

```vue
<script setup lang="kotlin">
import com.IceCreamQAQ.KVUE.*

var count by ref(0)
val twice by computed { count * 2 }
</script>

<template>
  <button @click="count++">
    {{ if (count == 0) "开始" else "$count / $twice" }}
  </button>
</template>
```

- [Counter.vue](src/Counter.vue) 使用 `script setup`。脚本在每个实例中运行一次，可以声明局部函数、类和委托变量。每条 import 单独一行，放在脚本开头。包声明、文件注解以及需要共享的类型和函数留在独立的 `.kt` 文件中。
- [Heading.vue](src/Heading.vue) 使用普通 `script`。声明放在 Kotlin 单例里，同一个模块的实例共享这些成员。避免在这里存放会随用户或 SSR 请求变化的状态。
- [Books.vue](src/Books.vue) 演示 `lang="kjs"`、可写委托和带类型的循环变量。使用 `var query by ref("")` 时可以直接写 `query`。使用 `val query = ref("")` 时，请在 Kotlin 运算和写入中显式写 `query.value`。
- [Legacy.vue](src/Legacy.vue) 使用 `<template expressions="js">` 保留 JS 表达式。普通脚本的 `fun setup()` 返回模板可见的记录。使用 `script setup` 时由脚本的最后一个表达式返回该记录，例如 `jso("count" to count)`。

## 模板表达式

Vue 负责标签、指令、事件修饰符、样式和渲染。插件从 Vue 模板语法树提取表达式，在同一个 Kotlin 作用域中生成函数。Vue 渲染时调用函数并追踪响应式读取。

| 示例 | 处理方式 |
| --- | --- |
| `{{ title ?: "无标题" }}`、`:title="book.title"` | Kotlin 计算表达式，返回的 Ref 在输出时解包。 |
| `v-if="count > 0"`、`v-show="visible"` | Kotlin 检查布尔条件。 |
| `@click="select(book)"` | Kotlin 在事件发生时执行语句。单个函数名简写为无参调用。首个事件参数可以用 `event` 访问，类型为 `dynamic`。 |
| `v-model.trim="query"` | 生成可写 computed。目标需要能在 Kotlin 里赋值，控件传入值的类型仍由调用方保证。 |
| `v-for="(book, i) in books.filter { it.enabled }"` | 使用 Kotlin 的 `mapIndexed` 推断元素和索引类型，再将每行的表达式函数交给 Vue。也可省略索引。 |

第一版只支持单个内联脚本和内联 HTML 模板。循环源需要支持 `mapIndexed` 和 `toTypedArray`，暂不支持解构、对象键值循环、带参数的作用域插槽和动态指令参数。模板的插值和属性仍受 HTML 引号、实体和 Vue 插值分隔符的约束。

暂未提供 Vue 编译宏、Kotlin 脚本中的组件自动注册、CSS 中的 Kotlin 表达式或内嵌 Kotlin 的 IDE 支持。从其他 `.kt` 文件导入这个组件时，当前只投影无声明参数、事件和插槽的默认组件。模板中的 Kotlin 表达式由 Kotlin 编译器检查，原始 `.vue` 文件还不能直接交给 vue-tsc 检查。

## 构建和开发

插件默认扫描 Vite 根目录下的 `src`，可以用 `kvueSfc({src:"client"})` 修改。kjs 0.0.7 在构建开始时读取磁盘上的 Kotlin 源码，所以插件会在这个目录下建立 `.kvue-sfc/`，并为它写入忽略规则。自定义 `kotlin.json` 的 `include` 时，确保覆盖该目录下的 `.kt` 文件。生成文件第一行标明原始组件路径，Kotlin 编译错误目前仍指向生成文件。

Vite 会在启动和开发时更新生成文件。只改 HTML 文本或样式可以保留实例状态。改动 Kotlin 脚本或表达式时，组件可能重新初始化。独立运行 kjs CLI 前先刷新生成文件。

```sh
node --input-type=module -e 'import { prepareKotlinSfc } from "@icecreamqaq/kvue/vite"; prepareKotlinSfc()'
npx kjs check
```

`npm test` 检查转换、客户端生产构建、DOM 交互、服务端渲染和 Kotlin 编译失败用例。仓库根目录的 `node kjs/dual.mjs --browser` 还会用无头 Chrome 验证开发时更新，需要按[双栈指南](../../README.md)准备 Playwright Core。
