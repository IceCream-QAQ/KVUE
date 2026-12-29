# KVUE 双栈往返验收

从 KVUE 仓库根目录运行。使用本次构建的 KVUE 归档和 Maven 文件仓库。kjs 0.0.7 已包含 [公开值投影](https://github.com/evil-kt/kjs/pull/168)、[泛型成员](https://github.com/evil-kt/kjs/pull/169) 和[空上界修复](https://github.com/evil-kt/kjs/pull/170)。这套验收不执行发布。

```sh
./gradlew packKjs
npm pack @evil-kt/kjs@0.0.7 --ignore-scripts
node kjs/demo/exports/run.mjs ./evil-kt-kjs-0.0.7.tgz --roundtrip
```

使用本机 Chrome 或通过 `CHROME_BIN` 指定浏览器。默认使用 Vue 3.5.44、TypeScript 6.0.3 和 vue-tsc 3.3.14。在已有 vue-tsc 的本地环境可以指定 `VUE_TSC` 的模块路径。省略 `--roundtrip` 只运行两个生产端到 Vue 的部分。

## 四条路径

| 生产端 | 中间包 | Kotlin 下游 | 运行时检查 |
| --- | --- | --- | --- |
| KMP | Vue 单文件组件 | KMP 导入器、KSP | 两种行、绑定、事件、槽、实例、卸载 |
| KMP | Vue 单文件组件 | kjs npm 导入与 FIR | 同上 |
| kjs | Vue 单文件组件 | KMP 导入器、KSP | 同上 |
| kjs | Vue 单文件组件 | kjs npm 导入与 FIR | 同上 |

1. 两套构建使用同一份 [RowPicker.kt](../app/src/shared/RowPicker.kt)。Kotlin 类保留原名，Vue 公共值为 `RowPickerComponent`。KMP 从生成目录得到配套 ES 模块，kjs 从文件导出和包入口取得同一份值。
2. [verify.mjs](verify.mjs) 分别检查 [合法模板](Consumer.vue)、[严格 TS 调用](check.mts)、[错误模板](Negative.vue) 和[原生 Vue 对照](Control.vue)。两组模板应分别在缺失 rows、错误数组、错误事件参数、行字段以及未声明槽上报告五处错误。随后验证 SSR 和实际挂载。
3. [Bridge.vue](Bridge.vue) 直接导入生产端公开值，透传作用域内容，将选择事件同时送给必填模型。Vite 生成运行时模块，vue-tsc 从该组件生成声明。中间包仅含 JS、声明和清单。
4. [matrix.mjs](matrix.mjs) 要求两个独立生成的 Vue 声明逐字节相同，才允许每种下游编译一次。KMP 使用包内声明生成接口，kjs 直接处理 npm 导入。[两端共享的消费源码](Downstream.kt.txt) 只替换 import。每个下游分别挂载两个生产端的实际 JS。
5. [roundtrip.mjs](roundtrip.mjs) 在 Chrome 中操作两类行，验证 `choose`、`vModel`、`bindModelValue`、事件计数、`first()` 及引用清理。最后交换 Book 和 Author 的字段。两套 Kotlin 编译器都必须逐项拒绝。

## 其他回归入口

| 层次 | 复测方式 | 检查重点 |
| --- | --- | --- |
| 运行时和 KVUI | [原测试对照](../../README.md#对照运行库和-kvui-的原始测试) 与 [parity.mjs](../../parity.mjs) | 按 Gradle 报告名称逐项匹配。当前 57 项。KMP 包装与 kjs 原生 ref 分别校验身份，共同校验读写 |
| 无框架宿主 | 在 kjs 运行 `npm test` 和 `npm run test:bindings` | 模块身份、可选值、约束、嵌套泛型、编辑失效及跨包导出 |
| IDEA | 在 kjs 运行 `npm run test:idea:bindings`，另打开 [Widgets.kt](../npm/src/Widgets.kt) | 独立 kjs 插件。未保存的 Vue 输入和公开 TS 值可以新增、删除及恢复。Book 应提示 title，不能访问 penName，泛型引用不能错配 |
| npm、SFC、手写接口 | `node kjs/demo/npm/verify.mjs /path/to/kjs.tgz /path/to/kvue.tgz` | 同页别名转发、原始属性键、链式监听器、复用槽与实例。Vue 模板与 Kotlin 正文更新保留父状态，故意写错字段再撤销可恢复 |
| KMP 与 kjs 装配 | [dual.mjs](../../dual.mjs) | 核对同批 Maven 与 npm 内容。Kotlin 自定义组件沿用 KSP，外部组件由 FIR 提供作用域 |

核对开发体验时应区分命令行检查、IDEA 插件与实际浏览器。构建成功不能替代严格的错误模板，补全可见也不能代替点击后观察真实状态。
