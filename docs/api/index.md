---
title: API 索引
description: KVUE 类型和函数速查，含 Kotlin 运行时和 KVUI 的 Dokka 参考手册。
---

<script setup>
import { withBase } from 'vitepress'
</script>

# API 索引

[KMP](../guide/start.md) 的 Maven 组名为 `com.icecreamqaq.kvue`，[KJS](../guide/kjs.md) 的 npm 包名为 `@icecreamqaq/kvue`。两种工程的 Kotlin 导入都从 `com.IceCreamQAQ.KVUE` 开始。\
下表按开发任务组织，完整签名和重载见对应模块的 Dokka 文档。

<div class="kv-reference">
  <a :href="withBase('/dokka/kvue-runtime/index.html')" target="_blank" rel="noopener"><strong>kvue-runtime</strong><span>组件、响应式与 Vue 互操作</span></a>
  <a :href="withBase('/dokka/kvui/index.html')" target="_blank" rel="noopener"><strong>kvui</strong><span>HTML 标签、属性与 DOM 事件</span></a>
</div>

## 组件声明

| 接口 | 用途 |
| --- | --- |
| [`@VueComponent`](../guide/components.md) | 为 Kotlin 类生成组件定义和调用入口 |
| [`@Prop`、`property`](../guide/props.md#输入属性) | 声明属性类型、默认值与必填约束 |
| [`@Emit`、`event`](../guide/props.md#事件回调) | 向父组件发送类型化事件 |
| [`@Expose`、`ComponentRef`](../guide/props.md#公开实例) | 通过组件引用调用已公开的方法 |
| [`@SlotNames`、`@Slot`](../slots.md) | 声明具名插槽、作用域参数和默认内容 |
| [`RenderFun`、`createApp`](../guide/components.md#挂载组件) | 描述组件内容并挂载应用 |

## 状态与生命周期

| 接口 | 用途 |
| --- | --- |
| [`ref`、`computed`、`shallowRef`](./runtime.md#ref-与-computed) | 保存响应式状态或计算派生值 |
| [`watch`、`watchEffect`、`watchMany`](./runtime.md#如何监听-by-ref) | 监听变化，处理副作用和清理 |
| [`provide`、`inject`、`onMounted`](./runtime.md#生命周期、注入和作用域) | 注入依赖、注册生命周期钩子 |
| [`effectScope`、`onScopeDispose`](./runtime.md#生命周期、注入和作用域) | 分组和停止副作用 |
| [`asVueRef`、`isRef`](./runtime.md#两种工程中的-vue-ref) | 区分 KMP 包装和 KJS 原生 Ref，传给 JS 库 |
| [`nativeRef`、`nativeRefs`、`nativeReadonlyRefs`](./runtime.md#读取-js-对象的属性引用) | 访问 JS 对象字段的可写或只读引用 |

## 渲染与表单

| 接口 | 用途 |
| --- | --- |
| [`div`、`input`、`button`、`text`](./kvui.md#写法) | 使用类型化 HTML 标签及文本节点 |
| [`p("正文")`、`span(content = ...)`](./kvui.md#直接传入文本) | 从 0.0.2 起直接传入文本，使用 `id =` 指定元素 ID |
| [`css`、`style`](./runtime.md#链式事件、样式与组件实例) | 链式设置样式和事件 |
| [`vModel`、`bindModelValue`](./kvui.md#原生表单双向绑定) | 处理表单读写和修饰符 |
| [`Fragment`、`show`、`directive`](../directives-and-builtins.md) | 控制多根结构、显示和指令 |
| [`Transition`、`KeepAlive`、`Teleport`](../directives-and-builtins.md) | 过渡、实例缓存和跨容器渲染 |
| [`defineAsyncComponent`、`Suspense`](../directives-and-builtins.md#suspense-与异步组件) | 异步加载与等待内容 |
