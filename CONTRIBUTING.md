# KVUE 贡献指南

欢迎提交代码、文档、示例和问题复现。如果你第一次接触 KVUE，可以先[运行 Element Plus 示例](README.md#运行交互示例)，或在 [Playground](README.md#构建文档站) 里修改一个组件。

## 报告问题

在 [Issues](https://github.com/IceCream-QAQ/KVUE/issues) 中描述你做了什么、预期结果和实际结果。下面这些信息有助于复现问题。

- KVUE 版本、能触发问题的最小组件和构建方式。KMP 工程请附 Kotlin、KSP、Gradle 和 JDK 版本，KJS 工程请附 `@evil-kt/kjs`、Node.js 和 Vite 版本。
- 如果是编译错误，请附上执行的命令和第一条相关报错。如果 IDE 和命令行的表现不同，请注明 IDEA 和插件版本。KMP 工程可附 **Tools → KVUE → Show Analysis Status** 中的相关信息，KJS 工程可附 `npx kjs env --explain` 和 `npx kjs deps --explain` 的相关输出。
- 如果是 Playground 问题，请注明浏览器、编译模式，以及从哪个示例开始修改。

提交前请从日志和配置中移除令牌、密码和私有仓库凭据。

## 找到对应模块

| 改动方向 | 代码入口 |
| --- | --- |
| 响应式状态、组件生命周期、Vue 互操作 | [kvue-runtime](kvue-runtime/) |
| HTML 元素和表单绑定 | [kvui](kvui/) |
| 组件模型、声明生成、KSP 符号读取 | [kvue-codegen-core](kvue-codegen-core/) · [kvue-ksp](kvue-ksp/) |
| JVM 与浏览器共用的诊断规则 | [kvue-diagnostics-core](kvue-diagnostics-core/) |
| 绑定展开、插槽提取和纯文本标签优化 | [kvue-compiler-plugin](kvue-compiler-plugin/) |
| KMP 工程的 TypeScript 和 JavaScript 组件导入 | [tools/js-components](tools/js-components/) |
| KJS 的 Vue、npm 组件和编辑器适配，双栈示例与验证 | [kjs/plugins](kjs/plugins/) · [kjs/demo](kjs/demo/) · [双栈构建说明](kjs/README.md) |
| 构建接入、IDEA 补全与导航 | [kvue-gradle-plugin](kvue-gradle-plugin/) · [kvue-idea](kvue-idea/) |
| 文档、交互示例和 Playground | [docs](docs/) · [示例源码](docs/examples/src/jsMain/kotlin/) · [编辑器与预览](docs/.vitepress/playground/) |

修改诊断时，可以先看[编辑器与构建如何共用诊断](docs/ide-and-build.md#编辑器与构建如何共用诊断)。如果问题出在生成的源码中，请修改生成器或输入声明，并在对应模块补上回归测试。

## 本地验证

在仓库根目录使用 JDK 21 和自带的 Gradle Wrapper。Windows PowerShell 下将 `./gradlew` 换成 `.\gradlew.bat`。浏览器测试需要 Chrome，必要时用 `CHROME_BIN` 指定可执行文件。

可以先按改动范围运行测试。

| 验证范围 | Gradle 任务 |
| --- | --- |
| 组件、响应式与生命周期 | `:kvue-runtime:jsBrowserTest` |
| 原生元素与表单 | `:kvui:check` |
| 第三方组件导入与浏览器接入 | `:js-component-importer:check` |
| 诊断规则与声明生成 | `:kvue-diagnostics-core:jvmTest :kvue-diagnostics-core:jsNodeTest :kvue-codegen-core:test` |
| 三个 Kotlin 编译器变体 | `:kvue-compiler-plugin:test :kvue-compiler-plugin-kotlin-2.3.21:test :kvue-compiler-plugin-kotlin-2.4.0:test` |
| Gradle 插件 | `:kvue-gradle-plugin:check` |

### KMP 与 KJS

修改共用运行库、生成器或 KJS 适配器时，用 JDK 21、Node.js 24 和 npm 在仓库根目录运行以下命令。

```sh
node --test kjs/distribution.test.mjs kjs/release.test.mjs
node kjs/dual.mjs
```

第二条命令会构建两个渠道的包，在临时目录验证独立应用的编译、交互和错误诊断。要保留应用，可加 `--consumers ../kvue-consumers` 并指定尚不存在的目录。只打包用 `./gradlew packKjs`。浏览器验证与正式发布见[双渠道发布说明](kjs/RELEASE.md)。

### Gradle 与 Kotlin 兼容性

要对比 KVUE、Vue 模板和 Vue JSX 的渲染耗时，可运行[订单表渲染基准](tools/render-benchmark/README.md)，分别查看渲染函数、DOM 更新和浏览器布局耗时。

要运行与 [GitHub Actions](.github/workflows/ci.yml) 相同的主工程和 Gradle 插件检查，在仓库根目录执行以下命令。

```bash
./gradlew '-Pkvue.exposeGeneratedSources=false' check :kvue-gradle-plugin:check
```

如果调整了发布依赖或 Kotlin 兼容性，先在仓库根目录[打包本地开发版本](kvue-gradle-plugin/README.md#local-build)，再用 Node.js 运行 `node tools/kotlin-compatibility/verify.cjs`。也可以在命令后追加单个版本号，例如 `2.5.0`。这组测试会编译并运行独立应用，同时核对无效代码的报错位置。

### IDEA 插件

安装 JDK 21 和 25，将 `JAVA_HOME` 指向 JDK 25。IDEA 插件是独立构建，请在主工程构建完成后运行。

```bash
./gradlew -p kvue-idea test buildPlugin verifyIdeaCompatibility
```

安装包位于 `kvue-idea/build/distributions/`。使用 `./gradlew -p kvue-idea runIde` 启动开发沙箱。详见 [IDEA 兼容性测试与本地 SDK 配置](docs/ide-and-build.md#idea-插件兼容性)。

### 文档与 Playground

按 [README](README.md#构建文档站) 安装依赖后，在 `docs/` 目录执行以下命令。

| 命令 | 用途 |
| --- | --- |
| `bun run dev` | 启动 VitePress，预览 Markdown 和主题改动 |
| `bun run generate` | 修改 Kotlin 示例、诊断规则或 API 后重新生成资源 |
| `bun run build` | 构建完整本地预览，检查链接和 Playground，并分别打包站点与 K2 |
| `bun run build:site` | 构建和检查不含 K2 镜像的文档站，只生成站点包 |
| `bun run build:compiler` | 仅打包浏览器 K2 编译器、配套库及其上游声明 |
| `bun run standalone` | 在 `build/playground-preview/` 生成仅支持 JavaScript 模拟编译的离线 HTML |

### 分开部署文档站和编译器

ZIP 都输出到仓库根目录的 `build/distributions/`。如果站点部署在子路径，请在构建前设置 `DOCS_BASE`，例如 `DOCS_BASE=/KVUE/ bun run build`。

1. 将 `kvue-docs.zip` 解压到静态站点根目录，使用 HTTP 服务访问。此时可浏览文档、使用 JS 预览与实时诊断，无需浏览器编译器。
2. 如需 K2，请先阅读[第三方许可](docs/THIRD-PARTY-NOTICES.md)，再将同次构建的 `kvue-playground-compiler.zip` 解压到同一目录，保留 `playground/` 的全部内容，并覆盖 `playground-config.json`。启用 K2 后，编译器仍然只在用户选择 K2 编译时下载。
3. 重新部署时保持上述顺序。要移除 K2，请用空目录重新部署纯站点包，并清理缓存中的旧镜像。仅关闭开关不会移除服务器上的旧文件。

`bun run build` 的 `docs/.vitepress/dist/` 保留双模式，方便本地运行 `bun run preview`。只发布文档时，请使用 `kvue-docs.zip` 或 `build:site` 生成的目录。站点许可文件位于 `licenses/` 和 `LICENSE-CC-BY-4.0.txt`，编译器包的上游声明及文件校验值位于 `playground/`。

## 提交 Pull Request

请说明改动解决的问题、如何验证，以及实际运行过的测试。如果改变了公开 API 或交互行为，请同步更新示例或文档。界面改动可以附上截图，方便评审者对照。

维护者可查阅 [GitHub Actions 与 Maven 发布](docs/ci-and-publishing.md)、[CNB 构建](docs/cnb-ci.md)和 [JetBrains Marketplace 上架说明](docs/jetbrains-marketplace.md)。

## 贡献内容的许可

请只提交你有权贡献的内容。除另有明确约定外，提交给项目的原创代码、示例、配置及文档站程序按 [Apache-2.0](LICENSE) 授权，提交给文档站的原创说明文字和技术图表按 [CC BY 4.0](docs/LICENSE.md) 授权。混合文件按内容区分，Markdown 中的代码示例仍按 Apache-2.0 授权。

引用或改编他人作品时，请注明作者、来源、适用许可和修改情况，保留已有权利声明，并在需要时更新[第三方声明](THIRD-PARTY-NOTICES.md)。不要将第三方材料统一标成 KVUE 原创内容。
