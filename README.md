<p align="center">
  <img src="kvue-idea/src/main/resources/META-INF/pluginIcon.svg" width="100" height="100" alt="KVUE">
</p>

<h1 align="center">KVUE</h1>

<p align="center">简体中文 · <a href="README.en.md" lang="en">English</a></p>

<p align="center"><strong>用 Kotlin/JS 编写类型安全的 Vue 3 组件</strong></p>

<p align="center">
  <a href="https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml"><img src="https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml/badge.svg?branch=master" alt="master 分支构建状态"></a>
  <a href="docs/ide-and-build.md#kotlin-兼容性"><img src="https://img.shields.io/badge/Kotlin-JS-7F52FF?logo=kotlin&amp;logoColor=white" alt="Kotlin/JS"></a>
  <a href="kvue-runtime/README.md"><img src="https://img.shields.io/badge/Vue-3-42B883?logo=vuedotjs&amp;logoColor=white" alt="Vue 3"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-56718D" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="#快速开始">快速开始</a> ·
  <a href="docs/guide/kjs.md">KJS 与 Vite</a> ·
  <a href="#构建文档站">Playground</a> ·
  <a href="#运行交互示例">Element Plus 示例</a> ·
  <a href="docs/api/index.md">API 索引</a> ·
  <a href="CONTRIBUTING.md">参与贡献</a>
</p>

在 `RenderFun` 里，`button { … }`、`Greeting()` 和 `ElInput(vModel = name)` 可以写在一起。它们分别是原生 HTML 元素、你写的 Kotlin 组件和第三方 Vue 组件。Kotlin 编译器检查参数类型和双向绑定，Vue 负责跟踪状态、更新界面和管理组件生命周期。

[![KVUE Playground 左侧是 Kotlin 源码，右侧是运行中的 Element Plus 输入框、开关和计数器](.github/assets/playground.png)](#构建文档站)

## KVUE 0.0.3 支持 KMP 和 KJS

同一个 Kotlin 组件可以在两种工程中运行。两端共用运行库、KVUI、KSP 处理器和编译器插件，按项目的构建工具选择一种接入方式即可。

| 工程 | 正式版依赖 | 接入指南 |
| --- | --- | --- |
| KMP · Kotlin Multiplatform 的 JS 目标 | [Maven Central](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.3) 上的 KVUE Gradle 插件和 KVUI | [配置 Gradle](docs/guide/start.md#在已有工程里使用) · [IDEA 项目向导](docs/new-project.md) |
| KJS · npm 与 Vite | [`@icecreamqaq/kvue@0.0.3`](https://www.npmjs.com/package/@icecreamqaq/kvue/v/0.0.3) 和 `@evil-kt/kjs@0.0.7` | [安装与挂载](docs/guide/kjs.md) · [导入 Vue 组件](docs/guide/kjs.md#导入-vue-组件) |

## 写一个组件

让 Kotlin 类继承 `Component`，用 `@VueComponent` 标记它，再用 `RenderFun` 描述界面。下面是 Playground 里的「双向绑定」示例。

```kotlin
@VueComponent
class Greeting : Component() {
    private var name by ref("Kotlin")

    override val body = RenderFun {
        input(vModel = name, placeholder = "输入名字")
        span(content = "你好，$name！")
    }
}
```

Playground 使用 KVUI 从 `0.0.2` 起支持的[文本简写](kvui/README.md#直接传入文本)，也可以写成 `span("你好，$name！")`。\
使用 `0.0.1` 时，请写成 `span { text("你好，$name！") }`。升级时请留意 [ID 参数变更](CHANGELOG.md)。

试着把输入框里的 `Kotlin` 改成自己的名字。`vModel` 将输入写回 `name`，Vue 的 `ref` 让问候语随之更新。再把 `var` 改成 `val`，编辑器会标出无法写回的绑定。

KSP 会生成 `GreetingVue`。KMP 在 `main()` 里调用 `createApp(GreetingVue.definition).mount("#app")`。KJS 可导出 `GreetingVue.definition.vue`，交给 Vite 项目中的 Vue 入口挂载。

[完整源码](docs/examples/src/jsMain/kotlin/Greeting.kt) · [挂载步骤](docs/guide/components.md#挂载组件) · [Element Plus 版本](docs/examples/src/jsMain/kotlin/ElementDemo.kt)

## 快速开始

**KMP + Gradle** 在插件和项目依赖的仓库列表中加入 `mavenCentral()`，再与 Kotlin Multiplatform、KSP 一起启用 `id("com.icecreamqaq.kvue") version "0.0.3"`。使用标准 HTML 元素时，在 `jsMain` 显式添加 KVUI。完整配置见[快速开始](docs/guide/start.md)。

**KJS + Vite** 在应用目录用 npm 安装，框架包已包含 KVUI。

```sh
npm install -D --save-exact @evil-kt/kjs@0.0.7 typescript@6.0.3 vite@8.4.4 @vitejs/plugin-vue@6.1.2
npm install --save-exact vue@3.5.44 @icecreamqaq/kvue@0.0.3
```

在 `kotlin.json` 中设置 `"platform": "browser"`，按 [Vite 指南](docs/guide/kjs.md)启用 `kotlinJs()` 和 `vue()`。两种工程的 Kotlin 导入都从 `com.IceCreamQAQ.KVUE` 开始。

### 运行交互示例

将 `JAVA_HOME` 指向 **JDK 21**，检出正式版并启动 KMP 的 Element Plus 示例。

```bash
git clone --branch v0.0.3 --depth 1 https://github.com/IceCream-QAQ/KVUE.git
cd KVUE
./gradlew -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

<details>
<summary>Windows PowerShell</summary>

```powershell
git clone --branch v0.0.3 --depth 1 https://github.com/IceCream-QAQ/KVUE.git
Set-Location KVUE
.\gradlew.bat -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

</details>

打开 [localhost:5173](http://127.0.0.1:5173)，试试切换开关、聚焦输入框，或修改 [Playground.kt](examples/element-plus-demo/src/jsMain/kotlin/demo/Playground.kt) 后保存。更多操作见[示例工程说明](examples/element-plus-demo/README.md)。

KJS 可以运行[书架和表格示例](docs/guide/kjs.md#运行仓库示例)。若要对照两端的泛型组件、作用域插槽、事件和 Vue Ref，在仓库根目录运行 `node kjs/dual.mjs --consumers ../kvue-consumers`。详见[双栈构建与验证](kjs/README.md)。

### 构建文档站

想直接在浏览器里改代码，可以从仓库根目录启动文档站。准备好 JDK 21、Node.js 和 Bun 即可，文档站直接使用仓库源码。

```bash
cd docs
bun install --frozen-lockfile
bun run dev
```

打开终端显示的地址，选择 **Playground**。默认使用 JavaScript 快速预览，也可以切换到浏览器内的 Kotlin K2 编译。两种模式共用实时诊断，源码留在浏览器中。K2 首次使用时才会下载编译器。

自行部署时，`bun run build:site` 可以只构建带 JS 预览的文档站。`bun run build` 分别生成站点包与可选的 K2 编译器包。详见[部署与许可说明](CONTRIBUTING.md#分开部署文档站和编译器)。

## 开发指南

| 能力 | 用法 |
| --- | --- |
| [组件接口](docs/guide/props.md) | 用 `@Prop`、`@Emit` 和 `@Expose` 声明输入、事件和公开方法。 |
| [状态与表单](docs/guide/binding.md) | 用 `ref` 保存状态，`computed` 计算派生值，`vModel` 绑定 [KVUI 元素](kvui/README.md)或自定义组件。 |
| [插槽](docs/slots.md) | 用 `slots.header` 插入标题，在作用域插槽里直接读取有类型的参数。 |
| [Vue 生态](docs/vue-js-components.md) | KMP 从 TypeScript 或 JavaScript 生成接口，KJS 支持直接导入 npm 和本地 Vue 组件。 |
| [IDEA 插件](docs/ide-and-build.md#两种工程的-ide-支持) | KMP 使用 [KVUE 插件](https://plugins.jetbrains.com/plugin/37402-kvue)，KJS 使用配套的 kjs 插件。查看 [Kotlin 兼容性](docs/ide-and-build.md#kotlin-兼容性)。 |

## 参与贡献

欢迎[报告问题](https://github.com/IceCream-QAQ/KVUE/issues)或提交 Pull Request。一个能复现问题的最小组件、一段更清楚的文档或一个新示例，都能帮助改进 KVUE。

[贡献指南](CONTRIBUTING.md) 介绍了各模块的职责、测试命令和提交建议。

## 许可证

KVUE 原创代码、示例和 Playground 程序采用 [Apache License 2.0](LICENSE)。文档站原创正文和技术图表采用 [CC BY 4.0](docs/LICENSE.md)。

项目图标基于 Evan You 设计的 Vue.js 标志调整了圆角和配色，适用 [Vue 美术资产条款](https://github.com/vuejs/art/blob/master/README.md)和 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)。第三方依赖、字体和可选的 K2 编译器镜像保留各自的许可。详见[第三方声明](THIRD-PARTY-NOTICES.md)。
