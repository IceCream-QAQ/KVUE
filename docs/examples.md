---
title: 交互示例
description: 直接操作由 KVUE 编译的组件，查看状态、表单和列表如何更新。
---

<script setup>
import LiveDemo from './.vitepress/theme/LiveDemo.vue'
</script>

# 交互示例

想修改代码？在 [Playground](./playground.md) 里调整初始值、按钮步长或计算公式，直接预览效果。

这些示例使用 KVUI 从 `0.0.2` 起支持的[文本简写](./api/kvui.md#直接传入文本)。\
复制到 `0.0.1` 工程时，将 `span("$count")` 写成 `span { text("$count") }`，按钮等标签同理。

示例由 Kotlin/JS、KSP 和 KVUE 编译器插件一起构建。\
下方代码省略了包名和导入，复制按钮会保留完整的 `.kt` 文件。\
点击运行结果右侧的重置按钮，可以重新创建组件实例。

## 计数器

连续点击加号或减号。\
`count` 是委托给 `ref` 的可写属性，按钮事件改变它的值时，中间的数字会随之更新。

<LiveDemo :names="['Counter']" />

[在 KMP 中挂载](./guide/components.md#挂载组件) · [在 KJS 中挂载](./guide/kjs.md#挂载计数器)

## 双向绑定

在输入框里写下你的名字。\
`vModel` 让输入值和 `name` 保持同步，右侧问候语读取的就是同一个属性。

<LiveDemo :names="['Greeting']" />

[理解绑定和回写规则](./guide/binding.md#双向绑定)

## 计算属性

每杯单价为 12 元。改变杯数时，`computed` 自动计算总价。\
试试将数量减到一杯，减号也会更新为禁用状态。

<LiveDemo :names="['Cart']" />

[查看 ref 和 computed 的完整用法](./api/runtime.md#ref-与-computed)

## 过滤列表

输入 `k` 或 `vue` 就能过滤列表。\
`query` 驱动计算属性，`key` 标记每一个列表项，清空输入框会恢复全部选项。

<LiveDemo :names="['FilterList']" />

[查看 KVUI 表单接口](./api/kvui.md#原生表单双向绑定)

## 运行完整应用

- [KMP · Element Plus](../examples/element-plus-demo/README.md#运行正式版) 演示导入第三方组件、打开对话框和获取组件实例。
- [KJS · 书架和表格](./guide/kjs.md#运行仓库示例) 演示在 Vite 中使用 Kotlin 泛型组件、本地 Vue 单文件组件和 Element Plus 表格。
