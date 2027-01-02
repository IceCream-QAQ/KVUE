# KVUI

KVUI 为 KVUE 提供标准 HTML 元素封装。两种工程都使用 `import com.IceCreamQAQ.KVUE.kvui.*`。

## 接入

[KJS + Vite](../docs/guide/kjs.md) 的 `@icecreamqaq/kvue` 已包含 KVUI 和编译器插件，直接导入即可。

[KMP + Gradle](../docs/guide/start.md#在已有工程里使用) 在 JS 目标中单独添加 KVUI，让它跟随插件版本。

```kotlin
kotlin {
    sourceSets {
        jsMain.dependencies {
            implementation("com.icecreamqaq.kvue:kvui:${kvue.version.get()}")
        }
    }
}
```

KVUI 传递依赖 `kvue-runtime` 和 Kotlin DOM API。\
标签扩展函数是包内已编译的普通 Kotlin API，IDE 可以直接解析、补全和导航，无需先生成 KSP 声明。\
`vModel` 和 `bindModelValue` 由 KVUE 编译器插件展开，KMP 通过 `com.icecreamqaq.kvue` Gradle 插件加载，KJS 通过 npm 包加载。

## 写法

### 直接传入文本

从 `0.0.2` 开始，`p`、`span`、`div`、`button`、`h1`–`h6`、`li`、`td` 等常用标签可以直接接收字符串。\
把正文放在第一位，或用 `content =` 指定。其他属性建议使用具名参数。

```kotlin
p("你好，$name！", id = "greeting")
span(content = "共 $count 条")
button("加一", onClick = { count++ })
div(className = "summary") {
    text("总计 ")
    strong("¥$total")
}
```

同一标签只能选一种内容写法。需要混排文字和子元素时，用尾随代码块，在其中调用 `text(...)`。\
直接传入的字符串在调用标签时求值，`p { text(name) }` 在构建子节点时读取 `name`。\
两种写法都按纯文本显示 HTML 标记。空字符串会保留一个空文本节点，`p()` 则没有子节点。

**从 0.0.1 升级**时，请将表示 ID 的 `div("container")` 改为 `div(id = "container")`。\
在 `0.0.1` 中显示正文仍需使用 `div { text("正文") }`。\
这项简写只适用于支持文本重载的 KVUI 标签，第三方组件仍按各自的接口传入内容。

### 组合表单控件

```kotlin
import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.kvui.*

@VueComponent
class Editor : Component() {
    private var name by ref("")
    private var enabled by ref(true)

    override val body = RenderFun {
        div(className = "editor", attributes = mapOf("data-testid" to "editor")) {
            label("名字", htmlFor = "name")
            input(id = "name", vModel = name, placeholder = "请输入")
            label {
                input(type = "checkbox", bindModelValue = enabled)
                text("允许保存")
            }
            button("保存：$name", type = "button", disabled = !enabled, onClick = { name = "KVUI" })
        }
    }
}
```

目前覆盖 111 个 HTML 标签，其中 54 个提供字符串重载。\
例如 `div`、`span`、`p`、`h1`–`h6`、`main`、`section`、`ul`、`li`、`table`、`tr`、`td`、`input`、`button`、`textarea`、`select`、`option`、`img`。\
与 Kotlin 关键字同名的标签写作 `` `object` `` 和 `` `var` ``。\
完整声明见 [Html.kt](src/main/kotlin/com/IceCreamQAQ/KVUE/kvui/Html.kt)。

这些函数直接创建字符串类型的 Vue VNode，不额外创建组件实例。\
尾随 lambda 构建子元素，返回值为 `ElementNode`，可以继续使用 `.property(...)`。\
`text(...)` 创建文本节点，字符串中的 HTML 标记按文本显示。\
`input`、`img`、`br` 等空元素没有 `content` 参数；`textarea` 通过 `value` 或绑定设置内容。

## 纯文本标签的编译优化

启用 KVUE 编译器插件后，下面两种写法都可以直接生成轻量的文本元素。\
业务代码不需要额外注解。

```kotlin
td { text(row.price) }
td(className = "col-price", title = row.price) { text(row.price) }
```

编译器只处理返回值未被使用、内容块只有一次 KVUI `text(...)` 调用的原生标签。\
标签参数按原顺序求值，文本表达式仍在构建 VNode 时读取。\
因此响应式读取、闭包捕获和兄弟节点间的求值顺序得以保留。\
空字符串仍会生成显式文本节点。

保存返回的节点、链式调用、传入 `attributes` Map、使用已有的 `RenderFun`、混合子节点或引用内容块自身的接收者时，继续走普通 DSL。\
动态 `element(...)` 和支持原生 `vModel` 的表单标签也保留原处理路径。\
编译器无法识别的调用会保留原样。

## 属性和事件

- 通用参数包括 `id`、`className`、`style`、`title`、`hidden`、`role`、`tabIndex`、`key` 和常用事件；`style` 接受 CSS 字符串。
- 标签还提供对应属性，例如 `a(href = ...)`、`img(src = ..., alt = ...)`、`input(disabled = ..., maxLength = ...)`、`label(htmlFor = ...)`。
- `onClick` 接收 `MouseEvent`；\
  键盘事件接收 `KeyboardEvent`；\
  焦点事件接收 `FocusEvent`；\
  `onInput`、`onChange`、`onSubmit` 等接收 DOM `Event`。\
  可直接调用 `preventDefault()` / `stopPropagation()`。
- 可选属性的 `null` 表示省略；`false`、`0` 和空字符串会正常传入。\
  `attributes: Map<String, Any?>` 接收未列出的原生属性、`data-*`、`aria-*` 或事件。\
  非 null 的显式参数优先于同名 `attributes` 条目；`attributes` 中的 null 保留给 Vue 处理。
- `key` 交给 Vue 管理节点身份。\
  按钮类型、表单提交等保留浏览器默认行为，需要普通按钮时显式写 `type = "button"`。

自定义元素或尚未提供的标签可以使用：

```kotlin
element("my-widget", attributes = mapOf("caption" to "Hello")) {
    text("Content")
}
```

## 原生表单双向绑定

`input`、`textarea`、`select` 均提供 `vModel` 和 `bindModelValue`，两者是同一个绑定的别名，不能同时使用。\
也可以手动传入 `modelValue = provided(value)` 和 `onUpdateModelValue = { ... }`；`provided(null)` 表示明确的空值。\
只有 update 回调而没有 modelValue 会报告参数错误。\
省略绑定时，它们就是普通 DOM 元素，可以自行组合 `value`、`checked`、`onInput` 和 `onChange`。

底层通过 Vue 的 `withDirectives` 应用 `vModelDynamic`，沿用原生表单语义：

| 元素 | 常用状态类型 | 行为 |
| --- | --- | --- |
| 文本 `input`、`textarea` | `String` / `String?` | input 更新，组合输入结束后再更新绑定值，null 显示为空字符串 |
| 单个 checkbox | `Boolean` | checked / change |
| 多个 checkbox | `Array<String>` 等 JS 数组 | 根据各输入框的 value 添加、移除选项 |
| radio | 与 value 对应的类型 | 选中后写入该选项的 value |
| 单选 select | 与 option value 对应的类型 | change 更新选中值 |
| 多选 select | `Array<String>` 等 JS 数组 | 写入选中值数组；使用 Kotlin `Array`，而不是 `List` / Kotlin `Set` |

原生属性 `value` 在 radio / checkbox 中表示选项值，与 `modelValue` 有不同用途。\
绑定后的表单状态以 modelValue 为准。\
`type = "file"` 不支持 model 绑定，应通过 `onChange` 读取文件。

```kotlin
input(vModel = name, modelModifiers = ModelModifiers(lazy = true, trim = true))
select(vModel = selected, multiple = true) {
    option("Kotlin", value = "kotlin")
    option("Vue", value = "vue")
}
```

`ModelModifiers` 支持 `lazy`、`trim`、`number`，按 Vue 对各元素的规则生效。\
`type = "number"` 自带数字转换；清空输入或无法转换时仍可能返回字符串，应选择能容纳这些值的状态类型，例如 `Any?`。\
由于原生 model 会随 input 类型、选项值和 multiple 改变，绑定参数类型是 `Any?`，回写时由编译器转换为目标变量类型。\
编译器和 IDE 能检查可写性、setter 可见性和参数冲突，但不能静态保证每个原生表单的返回值类型。

Vue 的行为依据：[表单输入绑定](https://vuejs.org/guide/essentials/forms.html)、[withDirectives](https://vuejs.org/api/render-function.html#withdirectives)。

## 维护

`kvui/tools/generate.cjs` 维护标签、属性与事件清单，生成并提交 `Html.kt`。\
修改后在仓库根目录运行：

```powershell
node kvui/tools/generate.cjs
```

`:kvui:checkKvuiElements` 检查生成结果是否过期，`:kvui:check` 及根 `check` 会执行它。\
生成器仅用于本仓库维护，消费方构建不执行此脚本。\
浏览器测试位于本模块的 `src/jsTest/kotlin/com/IceCreamQAQ/KVUE/kvui/DomTest.kt`，\
通过 `:kvui:jsBrowserTest` 单独运行，覆盖原生属性/事件、文本转义、key、组合输入、单双向更新、表单类型和修饰符。
