# KVUE 0.0.3 双栈构建

在应用中使用正式版，可以直接从 [Maven Central](../docs/guide/start.md#在已有工程里使用) 或 [npm](../docs/guide/kjs.md) 安装。KJS 应用的依赖如下。

```sh
npm install -D --save-exact @evil-kt/kjs@0.0.7 typescript@6.0.3 vite@8.4.4 @vitejs/plugin-vue@6.1.2
npm install --save-exact vue@3.5.44 @icecreamqaq/kvue@0.0.3
```

将 `kotlin.json` 中的 `platform` 设为 `browser`，在 Vite 中启用 `kotlinJs()` 和 `vue()`。正式版要求 kjs 至少为 `0.0.7`。详见[挂载计数器](../docs/guide/kjs.md#挂载计数器)。

KVUE 继续使用 Kotlin Multiplatform 维护一份实现。Gradle 先在本地 Maven 仓库生成运行库、KVUI、KSP、编译器和 Gradle 插件。Node 从同一次构建取出 kjs 所需文件，加入 Vue、KVUE 和编辑器适配器。kjs 应用可以独立使用 npm 和 Vite。

正式标签、归档验收、可信发布与失败恢复见[双渠道发布说明](RELEASE.md)。

两种 Kotlin 生产端、Vue 中间包与两种 Kotlin 下游的重现命令及检查项见[双栈往返验收](demo/exports/README.md)。

## 在 .vue 文件中编写 Kotlin（实验）

用当前源码构建的 npm 包新增了 `@icecreamqaq/kvue/vite` 入口。它支持 `<script setup lang="kotlin">`、普通 `<script lang="kotlin">` 和 `kjs` 别名。默认将模板中的插值、属性、事件、条件、循环和双向绑定表达式交给 Kotlin 编译。Vue 继续处理模板结构和样式。

[安装、示例及当前限制](demo/sfc/README.md) · [计数器](demo/sfc/src/Counter.vue) · [按书名过滤列表](demo/sfc/src/Books.vue)

## 从 Vue 使用 KVUE 组件

[RowPicker](demo/app/src/shared/RowPicker.kt) 使用 `@VueComponent(exportName = "RowPickerComponent")` 公开额外的 Vue 组件值。该名称须与原类和其他 JS 导出区分开。Kotlin 保留 `RowPicker<T>`、`RowPickerVue.definition` 和 `RowPickerVue.ref<T>()`。没有指定公开名的组件不会生成工厂。

- 支持 [projectExports](https://github.com/evil-kt/kjs/pull/168) 的 kjs 工程会在原类的文件模块和包入口导出组件。需要 kjs 0.0.7 或更高的兼容版本。
- KMP 使用 Kotlin/JS ES 模块输出。在本仓库根目录运行 `node kjs/export-vue.mjs <KSP生成目录> <编译后的入口.mjs> <组件入口.mjs>`。保留原模块及其依赖，发布生成的组件入口和同名 `.d.mts`。相对路径会从组件入口指回原始模块。

两边都从组件模型提取参数、事件、作用域插槽、`@SlotProp` 原名和 `@Expose` 成员。仅运行模块时读取 Vue 定义。当前处理常用标量、泛型变量、数组、Promise 与函数，不能安全表达的类型为 `unknown`。

```vue
<script setup lang="ts">
import {RowPickerComponent as Picker} from "./widgets.mjs"
const rows = [{title:"Vue"}]
</script>
<template>
  <Picker :rows="rows">
    <template #item="{row,choose}"><button @click="choose()">{{ row.title }}</button></template>
  </Picker>
</template>
```

运行 `./gradlew packKjs` 后执行 `node kjs/demo/exports/run.mjs /path/to/evil-kt-kjs-0.0.7.tgz`。脚本在临时目录构建 KMP 和 kjs 消费工程，逐项检查 TS 6、严格模板与原生 Vue 对照、SSR、实际 Chrome 交互和卸载。可通过 `CHROME_BIN` 指定 Chrome。

## 直接导入 npm Vue 组件

kjs `0.0.7` 支持直接导入 npm 组件，无需维护额外的组件清单。下面使用仓库中的 [sample-controls](demo/npm/controls) 示例包。KSP 仍然生成 Kotlin 自定义组件。KMP 导入器和已有的本地 Vue 单文件组件路径继续使用原有配置。

```kotlin
import npm.`sample-controls`.Action as Button

// 在 RenderFun 内
Button(label = "保存", key = "save") { span("提交") }
    .css { +"primary" }
    .onClick { message = it }
```

宿主支持 [FIR 作用域](https://github.com/evil-kt/kjs/pull/161) 和[可选输入](https://github.com/evil-kt/kjs/pull/162) 时，适配器为每个导出提供作用域和成员信息，所有组件共享同一组运行时函数。尾随块提供默认内容，旧的 `slotDefault` 仍然可用。`ActionVue.definition.vue` 与原始导出相同，`ActionVue.ref()` 可交给节点的 `.ref(...)`。可选属性接受 `provided(value)` 及其局部只读别名，`OptionalProp.Omitted` 不生成键，明确传入的 `undefined` 会保留键。

本地 `.vue` 文件与 npm 默认导出同样可以用组件内容块、实例、模型和链式事件。默认导出的伴生名称取文件或包名的末段，转为首字母大写的 Kotlin 名称。例如下列导入可直接使用 `ShelfGridVue.ref<Book>()`。已有的显式 `slotItem` 调用和手写 `@JsComponent` 路径继续可用。

```kotlin
import `components/ShelfGrid.vue`.default as Table
import `components/ShelfGrid.vue`.ShelfGridVue

// 在 RenderFun 内
Table(rows = books, key = "books", vModel = selected) {
    slots.item { span(row.title) }
}.onSelect { select(it.title) }
```

本地 SFC 仍由 Vue 插件执行和热更新。kjs 只读取声明，IDEA 中已导入的文件使用编辑缓冲区更新作用域。案例见 [Widgets.kt](demo/npm/src/Widgets.kt) 和 [浏览器回归](demo/npm/browser.mjs)。

适配器检查构造签名中的 `$props`、`$emit` 与 `$slots`，把公开实例方法投影给可空的 `onExpose`。原始 Vue 对象由模块直接导出，普通函数保持原有调用方式。只对无法投影的字段使用宽类型，并在组件元数据的 `vue.widened` 中记录对应 TS 类型。当前不提供模板编译或完整的 Vue 类型检查。

双向绑定的更新值默认必须能赋给目标变量。非空 Boolean 模型沿用 KVUE 的布尔转换。kjs 的 npm 投影另支持文本控件的一个窄化约定。输入和更新事件均明确为 `string | number` 时，非空 `String` 左值按文本接收数字。可空值、未知载荷和具名绑定不套用此规则。需要其他转换时可以显式传值和事件回调。

使用与 kjs 0.0.7 配套的 IDEA 插件。[生成两组构件](#生成两组构件)后，可从 npm 获取正式 CLI 归档运行[独立示例](demo/npm/src/Widgets.kt)。下列命令在临时目录分别安装两个归档，验证编译、错误位置、Vite 生产构建及浏览器交互。通过 `CHROME_BIN` 指定本机 Chrome。示例将可编辑的渲染组件和对外 JS 入口拆开，将表单状态存放在父组件中，支持子组件热替换。

```sh
npm pack @evil-kt/kjs@0.0.7 --ignore-scripts
node kjs/demo/npm/verify.mjs ./evil-kt-kjs-0.0.7.tgz build/dual/npm/icecreamqaq-kvue-0.0.3.tgz
```

### 可选属性

直接从 npm 导入组件时，可以传字面量、局部变量或表达式。Kotlin 具名实参直接对应 Vue 属性，省略的实参不会写入对象。

```kotlin
Defaults(id = "inherit")
Defaults(id = "default", variant = kotlin.js.undefined)
Defaults(id = "clear", variant = null)
Defaults(id = "edit", variant = "outline", enabled = false, amount = 0, text = "",
    modelValue = text, onUpdateModelValue = { text = it })
```

| 调用 | 原始 props 是否有键 | Vue 取值 |
| --- | --- | --- |
| 省略 | 无 | 组件默认值 |
| `kotlin.js.undefined` | 有 | 组件默认值 |
| 显式 `null` | 有 | 保留空值，属性声明须允许空值 |
| `false`、`0`、`""` | 有 | 保留传入值 |

已有的 KSP 导入接口继续使用 `provided(value)` 和 `provided(null)`。迁移到直接 npm 调用时可以直接传值。两条路径都由示例的独立编译测试覆盖。

### 表格和选择器

示例中的 `Grid` 与 `Choice` 使用 Vue 生成的泛型调用签名。适配器从返回值的 `__ctx` 读取属性、事件和插槽。表格根据每次调用的数组或原生列表推断行类型。作用域中独立声明的 `row`、`index` 和 `value` 分开处理，声明为 `unknown` 的列值仍需收窄。

选择器还依赖 [kjs 泛型记录实参检查](https://github.com/evil-kt/kjs/issues/147)。对于由单个布尔形参控制的 `Multi extends true ? V[] : V`，插件生成两个调用签名。模型确定 V，选项字段由 kjs 对照 V 检查。使用布尔字面量确定模式。可清空的模型需要显式允许空值。示例包含排序、筛选、行身份、单选、多选与清空的浏览器断言。

多层条件和递归类型可能超出当前能力。有可用的构造签名时，复杂的多参数组件可以沿用构造签名。KMP 和本地 SFC 的调用方式保持原样。

## 生成两组构件

在 KVUE 仓库根目录使用 JDK 21 和 Node.js 22.14+。库的 JS 代码由 Kotlin 2.3.21 编译。`kvue-runtime` 使用 `com.evil-kt.kjs:kjs-annotations:0.0.7`。npm 应用使用 `@evil-kt/kjs@0.0.7` 内置的同名注解。

默认由 Gradle 从 Maven Central 解析注解，应用从 npm 安装 `@evil-kt/kjs@0.0.7`。日常构建和 IDEA 同步忽略旧的 `kjs/.kjs/maven/` 目录。仅 KVUE 本身使用当前构建的 Maven 仓库和 npm 归档。

```sh
./gradlew packKjs
```

- `build/dual/maven/` 是文件型 Maven 仓库，包括 `com.icecreamqaq.kvue` Gradle 插件标记、插件实现、三个编译器变体和框架模块。若需要附带 Dokka 文档，执行 `./gradlew -PkvueCentral=true packKjs`。
- `build/dual/npm/icecreamqaq-kvue-0.0.3.tgz` 是 npm 安装包。同目录的 `.sha256` 可用来校验下载。包内的 `distribution.json` 记录六个共用模块、KotlinPoet 依赖及四个适配器的来源和 SHA-256。
- 版本来自 [gradle/kvue.version](../gradle/kvue.version)。[package.json](package.json) 是私有模板，组装后的归档可供其他工程安装。以上命令只写本地文件。

### 核对构件

`distribution.json` 的 `producer.kotlin` 来自两个 KLIB 的 `compiler_version`。处理器依赖的 KSP API 和运行库依赖的注解版本取自 Gradle 模块元数据。`consumer` 记录 kjs 应用使用的 Kotlin、KSP 与编译器插件变体。升级时一起复核 `kjs/distribution.mjs` 的受支持组合及集成用例。

运行 `node --test kjs/distribution.test.mjs` 可单独验证缺件、冲突、错误摘要、缺少传递依赖和不支持版本等反例。双栈脚本还检查实际归档中的每个文件、同一批 Maven 文件、应用和框架解析的 Vue 路径、共享标准库入口及 Gradle 解析的单份 DOM 和标准库。

## 验证下游依赖

使用下面的命令将两个消费者写到一个尚不存在的目录。它们分别拥有独立的源码、依赖和安装目录。命令会执行编译、挂载、交互和反例检查。可以直接用 IDEA 打开生成的 `kmp` 或 `app`。

```sh
node kjs/dual.mjs --consumers ../kvue-consumers
```

传入 `--browser` 可同时运行 KMP 生产包的 Chrome 检查和 kjs 的 Vite 热更新。两个消费者共享 `PickerProbe.kt`，在 jsdom 中核对作用域插槽、事件次数、双向模型和卸载。KMP 浏览器脚本直接加载 Gradle 的 UMD 产物和消费者自己的 Vue。两边都在临时目录编译同一份 `RejectPicker.kt.txt`，核对缺少必填参数和错误事件载荷。

本地联调未发布的 kjs 时，才向上述命令显式传入 `--kjs-release /path/to/kjs/release`。该目录由 kjs 的 `npm run pack:maven` 和 `npm run pack:npm` 生成。单独执行 Gradle 时可用 `-Pkjs.annotationsRepo=/path/to/kjs/release/maven/repository`。发布验收省略这两个参数。

不指定 `--consumers` 时，在临时目录运行并自动清理。`--pack-only` 只构建生产端，`--verify-only` 使用上次生成的两组构件，`--offline` 要求 Gradle、npm 和 kjs 的依赖已缓存。初次配置时允许联网拉取依赖。

[Gradle 示例](demo/kmp/build.gradle.kts)通过 `pluginManagement` 和依赖仓库的 `exclusiveContent` 限定 KVUE 的来源。项目从 `vendor/maven` 加载框架和 Gradle 插件，其他依赖从公共仓库解析。`verifyArtifacts` 会检查 KLIB、处理器、编译器插件的实际路径及注解版本。测试 Vue 运行时使用 jsdom。

```sh
cd ../kvue-consumers/kmp
./gradlew verifyArtifacts compileProductionExecutableKotlinJs
npm ci
npm run verify
```

[Vite 示例](demo/app/package.json)从 `vendor/` 安装 KVUE，kjs 按以上选项从本地归档或配置的 npm registry 安装。构建不调用 Gradle。新的 kjs 工程可以直接安装本地归档，启用 [Vite 插件](demo/app/vite.config.ts) 和 [浏览器环境](demo/app/kotlin.json)。

```sh
cd ../kvue-consumers/app
npm ci
npm run check
npm run build
npm run verify
node reject.mjs
npm run dev
```

两个工程各自编译一份相同的 [RowPicker](demo/app/src/shared/RowPicker.kt)。验证脚本对照两个渠道中六个 KVUE 二进制文件及 KSP 生成文件，并测试泛型约束、错列名、事件、插槽和实例方法。两个示例使用 Kotlin 2.5.0。KMP 侧使用 KSP 2.3.12，kjs 使用 2.3.15。

## 对照运行库和 KVUI 的原始测试

[parity.mjs](parity.mjs) 使用已有的独立 kjs 消费工程和对应 Kotlin 版本的 `kotlin-test-js` KLIB。测试直接取自两个模块的 `src/jsTest/kotlin`，不在应用内维护另一套副本。请先在 KMP 跑浏览器基准，再用单独安装的 kjs 消费工程复测。

```sh
./gradlew :kvue-runtime:jsBrowserTest :kvui:jsBrowserTest
node kjs/parity.mjs /path/to/app /path/to/kotlin-test-js-2.5.0.klib parity.json
```

消费工程需要从 npm 归档安装 KVUE 与 kjs，另有 Vue、Vite 和 Playwright Core。可通过 `KJS_PLAYWRIGHT` 指定 Playwright Core 的 ESM 入口，`CHROME_BIN` 指定浏览器。使用已包含 evil-kt/kjs#154 和 evil-kt/kjs#156 修复的 kjs 0.0.7。

脚本按方法名逐项比对 Gradle XML，先检查失败、跳过和清单差异。它只将测试注解替换成顺序调用入口，保留每个方法的源码与断言。测试模块获得运行库和 KVUI 的内部可见性。编译失败记录阶段并返回非零状态，运行失败逐项报告，不能通过删除测试或忽略失败来通过。

深层 reactive 的对象属性在 Vue 中会解包原生 ref。KMP 使用包装对象，kjs 使用原生 ref。测试按调用端独立指定预期，在浅层代理、数组和原始对象中核对身份，再检查双向写回、委托与 computed 的最终值。这个差异与模板或组件 DSL 的兼容性分开记录。

## 同时使用两个 IDEA 插件

在 KMP 项目中保留 KVUE 插件。kjs 项目只需安装配套 kjs 插件，编辑器声明由 KVUE 的 npm 适配器提供。两个插件可以同时启用。KVUE 插件按模块检查 kjs 导入的生成源码根和模块库，匹配时让出组件生成、诊断与跳转。单独存在 `kotlin.json` 或旧的缓存目录不会改变 KMP 分析。

遇到缺失或重复的声明时，先核对 kjs 状态栏、所选环境、已安装包的编辑器入口与插件筛选，再重新同步项目。旧版 KVUE 插件不能隔离时可先使用独立的 IDEA 配置。无需全局停用 Gradle。

## 类型从哪里来

| 用法 | 类型来源及运行行为 |
| --- | --- |
| Kotlin `@VueComponent class RowPicker<T : Any>` | KSP 为 Props、Emit、实例方法和作用域插槽保留 `T`，不同实参共享一份 Vue 定义。嵌套 `@Slot` 接口的参数名要与组件一致，`@SlotProp` 可以指定 JS 字段名 |
| [ShelfGrid.vue](demo/app/src/components/ShelfGrid.vue) | 从 `readonly T[]` 推断 `T`，传给事件、`v-model`、可空的前一行、嵌套记录及插槽回调。相同组件分别实例化为书籍和作者 |
| [RecordTable.vue](demo/app/src/components/RecordTable.vue) | 在真实的 Element Plus 表格上显式定义泛型边界。从 `ArrayList` 的元素类型推断单元格和选中事件，按 `keyof T` 检查行键与列名。表格接收原始集合，无需 `toTypedArray()` |
| `jso`、`jsDefaultExport`、底层 Vue `toRefs` | kjs 从 KLIB 读取注解。属性引用沿用 Vue 声明和具名 Ref，普通 Kotlin/JS 保留原来的函数签名和包装 |
| IDEA | npm 中的 [editor.mjs](plugins/editor.mjs) 使用同一个 KVUE 代码生成器和 kjs 的编辑器接口处理未保存声明。kjs 工程只需配套的 kjs IDEA 插件。传统 KMP 工程保留 KVUE 自己的插件 |

## 开发与验证

用 [Entry.kt](demo/app/src/Entry.kt) 集中导出 JS 入口，组件文件只保留组件实现。Vite 由 `@vitejs/plugin-vue` 接管模板，kjs 负责 Kotlin 源文件。`browser.mjs` 在生产预览和实际开发服务器上分别执行交互。它先修改 Vue 模板，再改泛型子组件的插槽索引，最后改父组件标题，逐步检查页面是否刷新及父组件状态。修改模板或子组件不会清空父组件已选中的行。不要把入口函数和可热替换的组件合并到同一文件，普通 ESM 导入方也会受到更改的影响。

## 边界

- 这里验证的是类型式 Vue SFC、固定载荷的事件元组或字面量调用签名、每个插槽一个作用域对象。复杂条件类型、运行时宏推断以及完整的模板类型检查仍有边界。
- `keyof T` 的字段检查面向可枚举行和字符串字面量。运行时拼接的键仍需业务校验。空 `jso()` 支持逐项写入。
- `RecordTable` 为库原有的宽泛输入补充了明确契约。未修改 Element Plus，也不会自动为任意第三方控件恢复丢失的泛型。
- 使用 kjs 插件时，若插槽字段错误导致外层 KVUI 控件重载解析失败，IDEA 可能同时报告后续 `.property(...)` 无法解析。先检查内层字段。

适配器改编自 Apache-2.0 许可的 [evil-kt/kjs](https://github.com/evil-kt/kjs) 示例，见 [KJS-LICENSE](KJS-LICENSE)。

## 属性引用

已有的 `toRefs(state)` 继续提供 Map，`toRef<Int>(state, "pages")` 可以直接用作 Kotlin 委托。需要原生属性对象时，显式选择 `nativeRefs` 或单个键的 `nativeRef`。只读输入使用 `nativeReadonlyRefs`，它在 Vue 中也通过只读代理读取。KMP 侧的这些原生入口返回 `dynamic`，原有强类型 Kotlin API 仍可使用。

```kotlin
val state = reactive(jso("title" to "A", "pages" to 5))
val properties = nativeRefs(state)
val title: String = properties.title.value
val pages: Int = nativeRef(state, "pages").value
properties.pages.value = pages + 1
val view = nativeReadonlyRefs(state)
check(view.pages.value == 6)
```

kjs 对已知键检查字段和赋值，动态键不保证精确。三个入口都要求 Vue 能访问实际的 JS 字段。不要把保留 Kotlin 私有存储名称的对象当作普通 JS 记录。

属性引用复用安装的 Vue 包中的 `toRef` 和 `toRefs` 签名。kjs 按导出符号恢复 `RefValue` 或 `ReadonlyRef`，保留属性委托和分字段推导。生成的声明能直接传给 TS 的 `watch`。只读入口同时限制替换引用和写入载荷。参见 [TS 6 正反例](demo/PropertyRefs.mts)。

```kotlin
val raw = jso("pages" to ref(5))
val deep = reactive(raw)
val number: Int = deep.pages
val original: RefValue<Int> = toRaw(deep).pages
val page: Int = nativeRef(shallowReactive(raw), "pages").value
```

深代理与取回原值的函数使用同组 `@JsProjection` 注解。上例中已知来源的 `toRaw(deep)` 恢复原始字段类型。若通过显式类型擦除或跨二进制边界丢失来源，逆操作沿用 Kotlin 声明。浅代理上的字段本身是 Ref，取属性引用后读取一次 `.value` 就得到数字。

## 作用域的返回值和清理

`EffectScope` 保留 Kotlin 包装。`run` 在回调返回 JS `undefined` 时向 Kotlin 提供 `null`，直接转发会丢失转换。`ScopeProbe.kt` 与 Vue 原生对照覆盖返回值、异常、嵌套、暂停和恢复、重复停止及清理顺序。两条消费路径共用相同测试。

## 验证 RefValue 的运行时表示

[RefProbe.kt](demo/app/src/shared/RefProbe.kt) 由两个下游编译，测试直接从 JavaScript 调用同一个 Kotlin 导出函数。两个工程的 `npm run verify` 对照以下行为。

| 场景 | KMP | kjs |
| --- | --- | --- |
| `ref(1)` 与 `asVueRef()` 的身份 | 两个对象，包装对象标记为 `markRaw` | 同一份原生 Vue Ref |
| Vue 直接读取 `reactive({ count: handle }).count` | 保留包装 | 自动解包并支持写回 |
| 局部和成员属性委托、泛型容器、同步监听 | 通过包装访问 | 直接访问原生引用 |
| `computed { ... }` | `ReadonlyRef` 外壳 | 原生只读引用，TS 侧不允许写入 |
| `ComponentRef` | 保留包装 | 保留包装和虚调用 |

`ReadRef` 的 `boxedInit = true` 只允许在消除包装时跳过用于保护外壳的 `markRaw(this)`。需要从 `Any` 判断引用时用 `isRef`。原生 Ref 没有 `RefValue` 的运行时类身份。KMP 保持 `reactive<T>` 的原始声明。在 kjs 下，`RefValue<T>` 显式关联到 Vue `Ref<T>`。`ref(ref(1)).value` 在 kjs 中为 `Int`，KMP 原生包装的两层读取仍有效。深入对象字段时通过 Vue 的真实类型契约区分原值、深层解包、浅代理、数组及 Map 元素。需要保留对象字段上的 Ref 时可用 `shallowReactive`。参见 [NativeRows.kt](demo/app/src/NativeRows.kt) 与 [reject.mjs](demo/app/reject.mjs)。

在 `app` 工程运行 `node incremental.mjs` 会修改函数体内的委托写入、检查常驻编译器，并直接执行更新后的 JS。`node browser.mjs` 使用 Playwright 和本机 Chrome 检查 Vite 热更新。

## 对照三种 ElTable 行

在生成的 `app` 启动 Vite，打开 `/?matrix`。页面用同一个 `RecordTable.vue` 分别接收 Kotlin 的 `StockItem`、`jso` 对象和 JS 模块产生的记录。每一列都通过作用域插槽和事件拿到本表的行。原始 Element Plus 入口接受的输入更宽，列名、键与插槽之间的关联由适配组件提供。KMP 通过共享的 `PickerProbe.kt` 验证 JS 记录与泛型插槽，不要求 Gradle 应用导入本地 Vue SFC。

`node browser.mjs` 在 Chrome 中逐步对照 Vue 原生数组的监听结果。绕过代理修改原值时不应立即刷新，经过代理编辑、追加、替换、清空和重新赋值则应同步更新三张表。点击各表的单元格后核对事件来源与次数。`node reject.mjs` 还会检查只读键赋值和跨表字段误用。
