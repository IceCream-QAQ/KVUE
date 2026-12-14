# 在浏览器里编译 KVUE 组件

这是一个可选的单文件 Kotlin/JS 实验。源码编辑、K2 编译和组件渲染都在浏览器中完成。它的依赖和构建与 [VitePress 文档站](../../README.md#构建文档站) 分开，访问普通文档不会加载 Wasm 编译器。

## 运行

准备 JDK 21、Node.js 22 或更高版本和 Bun。设置 `JAVA_HOME` 后，在仓库根目录执行以下命令。

```bash
cd tools/browser-kotlin
bun install --frozen-lockfile --ignore-scripts
bun run dev
```

打开 [127.0.0.1:4177](http://127.0.0.1:4177/)。可以用环境变量 `PORT` 修改端口。需要支持 WasmGC、Web Worker 和 `DecompressionStream` 的现代浏览器。

1. 选择 `Counter.kt`，将 `ref(0)` 改成 `ref(7)`，按 **Ctrl / ⌘ + Enter**。按钮应能把数字从 7 加到 8。
2. 把初始值改成未定义的 `noSuchName`，重新编译以检查行列号。点击「还原源码」回到原始示例。
3. 试用问候语、购物车和列表过滤。切换示例会放弃当前编辑。

## 编译链路

- 启动时，Gradle 从仓库源码生成 `kvue-runtime-js` 和 `kvui-js` 两个 KLIB。Node 将它们打包为编译器识别的库文件，合并到内存中的库清单。无需 Maven 发布凭据。
- 点击运行后，[LiveCodes 的 K2/Wasm 编译器](https://github.com/live-codes/browser-kotlin/blob/main/packages/kotlin-wasm/README.md) 在 Worker 中加载。选择 `target: 'js'`，让 Kotlin/JS 生成 ES 模块并使用 Vue 和 DOM。Wasm 在这里负责运行编译器。
- 本机服务只提供静态资源和预先准备的示例。编辑后的 Kotlin 不会提交给该服务。页面在独立的 `sandbox="allow-scripts"` iframe 中运行输出，下一次编译会替换这个 iframe。

本机测试中，临时测试页首次初始化约 4.5 秒，四个示例各编译约 1.9–2.6 秒。实际耗时取决于浏览器、设备和缓存。编译器和标准库合计约 32 MB 压缩传输量，另需组件库及其依赖。

## 适用范围

本实验固定 `@live-codes/kotlin-wasm@0.4.1`。它使用 Kotlin `2.5.0-dev-9169` 的编译器镜像。当前只支持单文件、默认包、固定依赖，未加载 KSP、KVUE IR 插件或第三方组件导入器。

- 使用 `ComponentDefinition("Counter", factory = { Counter() })` 创建组件入口。写上 `@VueComponent` 不会自动得到 `CounterVue`。
- 使用 `modelValue = provided(name)` 和 `onUpdateModelValue = { name = it as String }` 显式回写。直接写 `vModel = name` 可能通过编译，但渲染时会触发 KVUE 的绑定检查。
- 初始代码取自[文档示例](../../docs/examples/src/jsMain/kotlin)，只在准备内置示例时改成这些显式写法。编辑器按原样提交你改过的源码给本地 Worker。
- 仅用于本机调试自己信任的示例。不要直接作为公开执行任意代码的服务。页面隔离不能保证阻止死循环或资源耗尽。

若需要支持任意 KVUE 工程，优先考虑固定依赖、隔离的 JVM 编译服务。若坚持纯客户端，需要给编译器镜像增加 KVUE 编译器插件，并解决声明生成问题。镜像有独立的[第三方许可说明](https://github.com/live-codes/browser-kotlin/blob/main/packages/kotlin-wasm/THIRD-PARTY-NOTICES.md)，公开分发前需核对。
