<script setup>
import LiveDemo from '../.vitepress/theme/LiveDemo.vue'
</script>

# 状态与双向绑定

## 响应式状态

普通 Kotlin 属性的变化不会自动通知 Vue。\
将属性委托给 `ref`，就可以在事件里直接给它赋值。\
只读的派生值交给 `computed`。

```kotlin
private var quantity by ref(1)
private val total by computed { quantity * 12 }
```

`quantity` 更新时，读取 `total` 的组件会得到最新结果。[试试购物车](../examples.md#计算属性)。

KMP 和 KJS 的委托写法相同。把引用传给 JavaScript 库，或把它放进响应式对象时，参见[两种工程中的 Vue Ref](../api/runtime.md#两种工程中的-vue-ref)。

## 双向绑定

给输入框传入可写属性，输入的内容会写回到 `name`。\
试试在下面输入中文。

<LiveDemo :names="['Greeting']" />

`vModel` 是 `bindModelValue` 的别名。\
KVUE 编译器插件会把它展开成一次属性读取和事件回调中的赋值。\
理解展开后的代码有助于调试原生表单。

```kotlin
import com.IceCreamQAQ.KVUE.provided

// 在 RenderFun 中
input(
    modelValue = provided(name),
    onUpdateModelValue = { name = it as String }
)
```

- 目标必须可写。\
  `val`、普通表达式和不可访问的 setter 都会触发诊断。
- 同一次调用中只用一种写法。\
  不能同时传 `vModel` 和 `bindModelValue`，也不能与对应的显式属性或更新回调冲突。
- 自定义组件的 `visible` 和 `update:visible` 会生成 `bindVisible`。\
  只有 `modelValue` 配对时额外提供 `vModel`。

不同表单元素的写回类型可能不同，详见 [KVUI 表单绑定](../api/kvui.md#原生表单双向绑定)。

### Boolean 写回规则

当 `vModel` 或 `bindModelValue` 绑定到可写的**非空 `Boolean`** 时，编译器会在写回前按 JavaScript 的 `Boolean(value)` 规则将更新值转成布尔值。\
例如，Element Plus 的开关允许返回布尔值、数字或字符串，仍可以直接绑定到 `ref(true)`。

```kotlin
private var enabled by ref(true)

override val body = RenderFun {
    ElSwitch(vModel = enabled)
}
```

| 更新事件传来的值 | 写回 `enabled` |
| --- | --- |
| `false`、`0`、`-0`、`0n`、`NaN`、空字符串、`null`、`undefined` | `false` |
| `true`、非零数字、非空字符串、普通对象、数组 | `true` |

**字符串 `"false"` 和 `"0"` 都会写回 `true`**，因为它们都不是空字符串。\
转换只发生在更新回调中，传给 `modelValue` 的仍是原值。\
属性必须接受布尔值，目标必须可写。\
`Boolean?`、其他目标类型和 `bindVisible` 等具名绑定保留原有规则。

如果只希望布尔值 `true` 表示开启，显式传入 `modelValue` 和 `onUpdateModelValue`，回调会收到未经转换的原值。

```kotlin
ElSwitch(
    modelValue = enabled,
    onUpdateModelValue = { enabled = it == true },
)
```

如果开关使用 `"on"` 和 `"off"` 作为选项值，请在回调中明确比较 `it == "on"`，并把 `modelValue` 映射为相应的字符串。

## 监听变化

监听委托属性要传属性引用或读取函数。\
直接传 `watch(count)` 时，参数已经是一个取出的普通数值。

```kotlin
// 导入 com.IceCreamQAQ.KVUE.watch，在组件内注册
private var count by ref(0)

init {
    watch(::count) { value, old ->
        println("计数从 $old 变成 $value")
    }
    watch({ count * 2 }) { value, _ ->
        println("两倍计数为 $value")
    }
}
```

如果监听的是局部变量，使用 `watch({ count })`。\
需要暂停、停止或清理上一次请求时，参阅[监听器与清理](../api/runtime.md#如何监听-by-ref)。
