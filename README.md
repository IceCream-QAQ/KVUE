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
  <a href="#构建文档站">Playground</a> ·
  <a href="#运行交互示例">Element Plus 示例</a> ·
  <a href="docs/api/index.md">API 索引</a> ·
  <a href="CONTRIBUTING.md">参与贡献</a>
</p>

在 `RenderFun` 里，`button { … }`、`Greeting()` 和 `ElInput(vModel = name)` 可以写在一起。它们分别是原生 HTML 元素、你写的 Kotlin 组件和第三方 Vue 组件。Kotlin 编译器检查参数类型和双向绑定，Vue 负责跟踪状态、更新界面和管理组件生命周期。

[![KVUE Playground 左侧是 Kotlin 源码，右侧是运行中的 Element Plus 输入框、开关和计数器](.github/assets/playground.png)](#构建文档站)

## 写一个组件

让 Kotlin 类继承 `Component`，用 `@VueComponent` 标记它，再用 `RenderFun` 描述界面。下面是 Playground 里的「双向绑定」示例。

```kotlin
@VueComponent
class Greeting : Component() {
    private var name by ref("Kotlin")

    override val body = RenderFun {
        input(vModel = name, placeholder = "输入名字")
        span { text("你好，$name！") }
    }
}
```

试着把输入框里的 `Kotlin` 改成自己的名字。`vModel` 将输入写回 `name`，Vue 的 `ref` 让问候语随之更新。再把 `var` 改成 `val`，编辑器会标出无法写回的绑定。

在自己的项目中，KSP 会生成 `GreetingVue`。在 `main()` 里调用 `createApp(GreetingVue.definition).mount("#app")`，就能把组件挂载到网页上。

[完整源码](docs/examples/src/jsMain/kotlin/Greeting.kt) · [挂载步骤](docs/guide/components.md#挂载组件) · [Element Plus 版本](docs/examples/src/jsMain/kotlin/ElementDemo.kt)

## 快速开始

已有 Kotlin/JS 项目可以直接看[接入步骤](docs/guide/start.md#在已有工程里使用)，也可以在 [IntelliJ IDEA 中创建项目](docs/new-project.md)。

> [!NOTE]
> [`0.0.1`](gradle/kvue.version) 可通过 GitHub Packages 或本地 Maven 仓库使用。Maven 组名和 Gradle 插件 ID 使用小写的 `com.icecreamqaq.kvue`，Kotlin 导入保留 `com.IceCreamQAQ.KVUE`。

### 运行交互示例

准备好 **JDK 21**，将 `JAVA_HOME` 指向它。以下命令会把当前源码打包到仓库内的 `.gradle/kvue-demo-repository`，然后启动示例。无需配置 GitHub 令牌。

```bash
git clone https://github.com/IceCream-QAQ/KVUE.git
cd KVUE
./gradlew --init-script tools/publish-demo.gradle \
  -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
./gradlew -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

<details>
<summary>Windows · PowerShell</summary>

```powershell
git clone https://github.com/IceCream-QAQ/KVUE.git
Set-Location KVUE
.\gradlew.bat --init-script tools/publish-demo.gradle `
  '-Pkvue.exposeGeneratedSources=true' `
  publishAllPublicationsToKvueDemoRepository `
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
.\gradlew.bat -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

</details>

打开 [localhost:5173](http://127.0.0.1:5173)，试试切换开关、聚焦输入框，或修改 [Playground.kt](examples/element-plus-demo/src/jsMain/kotlin/demo/Playground.kt) 后保存。更多操作见[示例工程说明](examples/element-plus-demo/README.md)。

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
| [Vue 生态](docs/vue-js-components.md#接入一个-npm-组件库) | 从 TypeScript 声明或 JavaScript 源码生成 Kotlin 接口，配合[指令与内置组件](docs/directives-and-builtins.md)使用。 |
| [IDEA 插件](docs/ide-and-build.md#idea-如何选择项目的-kvue-版本) | 首次构建前就能补全组件参数、定位绑定错误和跳转到源码。查看 [Kotlin 兼容性](docs/ide-and-build.md#kotlin-兼容性)。 |

## 参与贡献

欢迎[报告问题](https://github.com/IceCream-QAQ/KVUE/issues)或提交 Pull Request。一个能复现问题的最小组件、一段更清楚的文档或一个新示例，都能帮助改进 KVUE。

[贡献指南](CONTRIBUTING.md) 介绍了各模块的职责、测试命令和提交建议。

## 许可证

KVUE 原创代码、示例和 Playground 程序采用 [Apache License 2.0](LICENSE)。文档站原创正文和技术图表采用 [CC BY 4.0](docs/LICENSE.md)。

项目图标基于 Evan You 设计的 Vue.js 标志调整了圆角和配色，适用 [Vue 美术资产条款](https://github.com/vuejs/art/blob/master/README.md)和 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)。第三方依赖、字体和可选的 K2 编译器镜像保留各自的许可。详见[第三方声明](THIRD-PARTY-NOTICES.md)。
