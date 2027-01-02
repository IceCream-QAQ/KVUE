# 更新日志

## 0.0.3（正式版）

- 同时提供 [KMP + Gradle](docs/guide/start.md) 和 [KJS + Vite](docs/guide/kjs.md) 两种接入方式。正式包见 [Maven Central](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.3) 和 [npm](https://www.npmjs.com/package/@icecreamqaq/kvue/v/0.0.3)。
- 从同一次构建生成 Maven 和 npm 构件。kjs 应用最低需要 `@evil-kt/kjs@0.0.7`，使用 IDEA 时也请同步升级 kjs 插件。
- 支持从 npm 和本地 Vue 单文件组件直接导入标准 DSL，保留双向绑定、泛型插槽、链式事件与实例引用。
- 使用 `@VueComponent(exportName = "RowPickerComponent")` 可额外导出带泛型声明的 Vue 组件值，保留原 Kotlin 类名。
- 原生 `@VueComponent` 支持类型参数，Prop、事件、作用域插槽及暴露方法共享调用点推断的类型。
- `kvue-runtime` 的 JS 变体依赖 `com.evil-kt.kjs:kjs-annotations:0.0.7`，为 `jso`、`jsDefaultExport` 和 `toRefs` 提供 kjs 调用签名。传统 Kotlin/JS 保持原有函数类型。
- 支持[复用渲染块和按条件提供具名插槽](docs/slots.md#节点配置与复用)。省略插槽时保留子组件的兜底内容。
- 新增 `nativeRef`、`nativeRefs` 和 `nativeReadonlyRefs`，用于读取 JS 对象的属性引用。
- 同一份 KLIB 在 KMP 下保留 `RefValue` 包装，在 kjs 下使用原生 Vue Ref，支持泛型传递、属性委托和 Vue 响应式写回。

## 0.0.2

### 破坏性变更

KVUI 的 54 个 HTML 标签新增 `content: String` 重载。**首个位置传入的字符串现在是正文，原先表示元素 ID。**\
例如，`div("container")` 在升级后仍能编译，但会显示文字 `container`。依赖该 ID 的样式和选择器将失效。

| 意图 | 0.0.1 | 0.0.2 |
| --- | --- | --- |
| 设置 ID | `div("container")` | `div(id = "container")` |
| 设置 ID 并渲染子节点 | `div("root") { … }` | `div(id = "root") { … }` |
| 显示纯文本 | `p { text("你好") }` | `p("你好")` 或 `p(content = "你好")` |
| 文本按钮 | `button(onClick = { save() }) { text("保存") }` | `button("保存", onClick = { save() })` |

这些标签的属性参数顺序也有调整。升级前请将按位置传入的属性改成具名参数，并重新编译依赖 KVUI 的模块。\
原有尾随代码块仍然可用。字符串内容与代码块不能同时提供。字符串参数在调用时求值，代码块在构建子节点时执行。

受影响的标签如下。

- `div`、`span`、`p`、`h1`–`h6`、`address`、`blockquote`、`pre`、`title`
- `a`、`button`、`label`、`legend`、`option`、`output`、`summary`
- `li`、`dt`、`dd`、`caption`、`td`、`th`、`figcaption`
- `abbr`、`b`、`bdi`、`bdo`、`cite`、`code`、`data`、`del`、`dfn`、`em`、`i`、`ins`、`kbd`、`mark`、`q`、`rp`、`rt`、`ruby`、`s`、`samp`、`small`、`strong`、`sub`、`sup`、`time`、`u`、`var`

### Playground

JavaScript 模拟编译和浏览器内 Kotlin K2 编译均支持文本简写。编辑器提供两种重载的补全和参数提示。
