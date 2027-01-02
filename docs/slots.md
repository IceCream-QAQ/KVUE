# 插槽

组件内容块可以同时提供默认内容和具名插槽：

```kotlin
AComponent {
    slot("header") {
        text("头部内容")
    }
    text("默认插槽内容")
    slot("footer") {
        text("底部内容")
    }
}
```

这里带有内容块的 `slot(name) { ... }` 向子组件提供插槽。\
子组件在自己的 `body` 中通过 `slot("header")`、`slot()` 和 `slot("footer")` 决定渲染位置。

## 具名简写与名称冲突

声明了插槽名称的组件会生成专属的 `slots` 命名空间：

```kotlin
AComponent {
    slots.header {
        text("头部内容")
    }
    text("默认插槽内容")
    slots.footer {
        text("底部内容")
    }
}
```

`slots.header {}` 表示插槽，`com.IceCreamQAQ.KVUE.kvui.header {}` 或导入后的 `header {}` 仍然表示 HTML 元素。\
不会生成裸露的 `header`、`footer` 插槽函数，因此它们不会遮蔽同名组件或 DOM 函数。

原生 Kotlin 组件通过 `@SlotNames` 声明名称：

```kotlin
@VueComponent
@SlotNames("header", "footer")
class AComponent : Component() {
    override val body = RenderFun {
        div {
            slot("header")
            slot()
            slot("footer")
        }
    }
}
```

名称可以从基类继承。\
`@SlotNames` 用于生成命名成员，不限制显式 `slot("任意名称")` 的使用。

插槽出口不带内容块。\
需要向 Vue 模板等父组件传递作用域参数时，写成 `slot("item", mapOf("row" to row))`，参数会作为普通 JS 对象传给父组件的插槽函数；省略时传空对象。

第三方组件从 TypeScript 的 `$slots` 声明读取名称，并由 KSP 和 IDEA 生成相同的成员。\
读取不到名称时仍可使用显式写法。\
非普通标识符会转换为 Kotlin 成员名，例如 `empty-state` 对应 `slots.emptyState`；转换重名时添加 `Slot` 后缀。

## 作用域插槽

插槽参数挂在 lambda 的接收者上，可以直接访问字段或写 `this.字段`。\
接收者继承 `RenderGroup`，因此仍可调用 `text()`、`div()` 和组件函数：

```kotlin
ElTableColumn(label = "名字") {
    slots.default {
        text(this.row.name as String)
        text(index.toInt().toString())
    }
}
```

这里 `row`、`column` 来自 Element Plus 的插槽参数。\
原始 `$index` 转换为 Kotlin 成员 `index`，类型为 `Double`。\
IDEA 在首次构建前提供相同的字段补全和类型检查。\
固定记录和同一组件内可表达的泛型保留字段类型，原始 `unknown` 需要在使用前收窄。\
上例的 `ElTableColumn` 与提供数据的 `ElTable` 是独立组件，导入器无法跨两者证明行类型，因而保留 `dynamic`。

进入嵌套的 DOM 或组件 lambda 后，`this` 按 Kotlin DSL 规则切换到新的渲染作用域。\
可先保存字段，或显式引用外层接收者：

```kotlin
ElTableColumn {
    slots.default {
        val item = row
        div { text(item.name as String) }
        span { text(this@default.index.toInt().toString()) }
    }
}
```

默认作用域插槽使用 `slots.default { ... }`。\
组件块里的普通内容仍是无参数的隐式默认插槽，不能与显式默认插槽混用。

### Kotlin 组件声明

在组件中声明一个带 `@Slot` 的嵌套接口，其 `val` 属性就是该插槽的参数。\
接口只作为声明，不需要创建实例；普通 Kotlin 数据类型也可直接传递：

```kotlin
data class Row(val name: String)

@VueComponent
class RowView : Component() {
    @Slot("item")
    interface Item {
        val row: Row
        val index: Int
        val note: String?
    }

    override val body = RenderFun {
        slot("item", mapOf("row" to Row("Kotlin"), "index" to 0, "note" to null))
    }
}

// 父组件的渲染块
RowView {
    slots.item {
        text(row.name) // Row 类型，支持补全与检查
        text(index.toString())
    }
}
```

`@Slot` 同时声明插槽名称，无需再加入 `@SlotNames`。\
支持从基类继承插槽声明，以及接口属性继承中的具体泛型替换。\
属性必须是可访问的 `val`。\
`@SlotProp("原始名称")` 可指定 JS 字段名。\
与接收者自身 API 冲突的字段会追加 `Prop`，例如原始 `slotProps` 字段生成 `slotPropsProp`。

从 0.0.3 起，原生 `@VueComponent` 也可以带类型参数，例如 `RowPicker<T : Any>`。嵌套的 `@Slot` 接口要按顺序重复组件的类型参数名，如 `interface Item<T> { val row: T }`。

向 `rows: Array<T>` 传入 `Array<Book>` 时，`slots.item { text(row.title) }` 中的 `row` 是 `Book`。事件回调和 `RowPickerVue.ref<Book>()` 暴露的实例方法沿用这一类型。传入其他类型的数组时会重新推断，Vue 仍然复用同一个组件定义。手写 `@JsComponent` 接口也支持带类型参数的插槽。

出口仍接受 `Map<String, Any?>`，组件作者需要保证传出的名称和类型符合接口；接口不会自动验证运行时 JS 数据。

### 未知插槽与原始参数

显式 `slot("name")` 和节点上的 `.slot("name")` 提供通用 `SlotScope`。\
通过 `slotProps` 访问原始 JS 对象，或用 `slotProp<T>("name")` 明确指定类型：

```kotlin
AComponent {
    slot("item") {
        text(slotProps.row.name as String)
        val index = slotProp<Int>("index")
        text(index.toString())
    }
}
```

每次子组件调用插槽都会创建独立的接收者，同名插槽多次调用、循环渲染和响应式更新不会复用上一次参数。\
原有 `RenderFun` 可以继续直接传给插槽，无需适配。\
不要在调用结束后继续向这个接收者添加节点。

第三方类型读取支持 `$slots`、函数组件的上下文，以及 Vue 声明生成器的泛型 SFC `__ctx.slots`。\
JavaScript 的 JSDoc 若提供相应签名也可读取；\
没有声明的动态 JS 插槽只能使用原始参数入口，不执行源码推测字段。

## 延迟执行与声明位置

内嵌插槽依赖 KVUE 编译器插件。\
编译器将顶层具名插槽声明与默认内容分开：建立组件节点时登记插槽，其渲染代码仍在子组件调用相应插槽时才执行。\
普通语句和局部变量留在默认插槽中；子组件没有调用默认插槽时，这些语句也不会执行。

当前要求：

- 内嵌的 `slot(...) {}`、`slots.xxx {}` 应直接放在组件内容块顶层。\
  写在 `div {}` 等元素内容里的 `slot(name) {}` 会报编译错误，不会被当成当前组件的插槽出口。
- 具名插槽不能引用在该组件内容块中声明的默认插槽局部变量。\
  共享值应声明在组件调用之前，或者分别放入各插槽内部。
- 显式的 `slot("default") {}` 与普通默认内容不能混用。

编译期和 IDEA 都会检查不合法的声明位置及局部变量引用。\
例如共享值应这样放置：

```kotlin
val title = "标题"
AComponent {
    slots.header { text(title) }
    text(title)
}
```

插槽内部可以正常使用条件、循环、嵌套组件和双向绑定。\
按条件决定是否提供整个具名插槽时，可以先选出内容，再传给生成的类型化入口。

```kotlin
val actions: RenderFun? = if (canSave) RenderFun { button("保存") } else null
val form = RenderFun { text("表单内容") }
AComponent {
    slots.header(actions)
    render(form)
    slots.footer { text("底部") }
}
```

`slots.header(null)` 会省略该插槽。`slots.header(RenderFun {})` 会注册一个返回空内容的插槽。接收方可以观察到插槽是否存在。两者在使用 `fallback` 的出口上都能触发兜底内容。传入的块在插槽被渲染时才执行。

名称要到运行时才能确定时，仍可以直接配置返回的节点。

```kotlin
AComponent {
    text("默认内容")
}.apply {
    if (showHeader) {
        slot("header") { text("可选头部") }
    }
}
```

## 节点配置与复用

| 场景 | 原有写法 | 现在也可以写 |
| --- | --- | --- |
| 复用表单块 | `with(form) { invoke() }` | `render(form)` |
| 可选具名插槽 | `if (actions != null) node.slot("header", actions)` | `slots.header(actions)` |
| 转发有类型的行 | `with(rowBlock) { invoke() }` | `renderSlot(rowBlock)` |

`RenderGroup.render` 在当前容器中按调用顺序追加内容，传入 `null` 时不追加节点。转发需要行参数的插槽时，导入 `com.IceCreamQAQ.KVUE.vdom.renderSlot`。它沿用当前插槽的接收者，保留行、索引和回调。KMP 和 kjs 消费者共用[行插槽与面板示例](../kjs/demo/app/src/shared/PickerProbe.kt)。

原有节点注册方式继续可用，并保留具体节点类型：

```kotlin
AComponent()
    .slot("header") { text("头部") }
    .slot("footer") { text("底部") }
    .style { this["padding"] = "12px" }
```

同名插槽多次注册时，内容按注册顺序拼接。\
拥有对应事件的组件可以继续链式注册事件。

组件尾随块的类型现在是 `ComponentContent<AComponentVue.Content>`，其接收者继承 `RenderGroup`，并提供该组件的 `slots`。\
辅助类型放在 `AComponentVue` 对象内部，避免与组件库中已有的 `XxxContent` 等组件同名。\
已有的独立 `RenderFun` 可以通过 `com.IceCreamQAQ.KVUE.vdom.asComponentContent` 适配：

```kotlin
val reusable = RenderFun { text("复用内容") }
AComponent(content = reusable.asComponentContent())
```

升级时，KMP 工程保持 KVUE 各模块版本一致，KJS 工程更新 `@icecreamqaq/kvue` 和配套的 kjs 工具链。重新生成旧组件接口，并检查[对应的 IDE 插件](./ide-and-build.md#两种工程的-ide-支持)。

## 插槽出口的兜底内容

在组件自己的 `body` 中，通过命名的 `fallback` 参数指定内容：

```kotlin
slot("header", fallback = RenderFun { text("默认标题") })
slot("item", props = mapOf("row" to row), fallback = RenderFun { text("暂无内容") })
```

插槽未提供、返回空数组，或只返回注释及空 Fragment 时，才执行兜底内容；正常插槽会收到 `props`，并按 Vue 的依赖追踪规则更新。\
空文本节点仍视为有效内容。\
使用命名参数可与向子组件声明插槽的 `slot("header") { ... }` 区分，原有声明位置检查保持有效。
