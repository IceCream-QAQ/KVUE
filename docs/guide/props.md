# 属性与事件

父组件用属性给出数据，子组件用事件通知父组件。\
以一个保存按钮为例，按钮接收标题，点击时把标题交给调用方。

## 输入属性

```kotlin [SaveButton.kt]
package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.*
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
class SaveButton : Component() {
    @Prop
    private val label by property("保存")

    @Emit
    private val saved: (String) -> Unit by event()

    override val body = RenderFun {
        button(onClick = { saved(label) }) { text(label) }
    }
}
```

`property("保存")` 的默认值在每个组件实例中计算。\
只声明 `property()` 时，必须把属性标为必填。

| 声明 | 调用时的含义 |
| --- | --- |
| `@Prop(required = true)` | 必须提供，或用相应的双向绑定参数满足要求 |
| 可选非空属性 | 省略或传 `null` 时使用默认值 |
| 可选可空属性 | 省略时使用默认值，显式传空可写 `provided(null)` |

上表适用于 KSP 生成的 Kotlin 组件接口。[KJS 直接导入的 npm 组件](./kjs.md#导入-vue-组件)可以直接传 `null` 给可空属性。要使用 Vue 默认值，省略对应参数即可。

## 事件回调

事件名 `saved` 会生成 `onSaved` 参数和同名链式方法。\
下面两种调用可以选择任一种。

```kotlin
SaveButton(label = "保存草稿", onSaved = { label -> println(label) })
SaveButton().onSaved { label -> println(label) }
```

如果同时使用参数回调和链式回调，先调用参数回调，再按书写顺序调用链式回调。\
同一节点的同一事件只登记一次相同的函数引用。

## 公开实例

需要由父组件主动触发动作时，在子组件里用 `@Expose` 显式公开方法。\
在[计数器](./components.md)类中加上以下成员并导入 `com.IceCreamQAQ.KVUE.annotation.Expose`。

```kotlin
@Expose
fun reset() { count = 0 }
```

在父组件初始化时创建一次引用，渲染时绑定。\
组件挂载后才能读取实例，卸载后它会恢复为 `null`。

```kotlin
private val child = CounterVue.ref()

override val body = RenderFun {
    div {
        Counter().ref(child)
        button(onClick = { child.value?.reset() }) { text("重置") }
    }
}
```

公开方法可以使用组件类的类型参数，例如 `RowPicker<T>` 中的 `@Expose fun first(): T`。方法自身不能声明新的类型参数，也不支持 `suspend`、扩展接收者、默认参数和 `vararg`。\
需要暴露复杂操作时，可另外提供一个签名明确的包装方法。\
详见[组件实例和链式事件](../api/runtime.md#链式事件、样式与组件实例)。
