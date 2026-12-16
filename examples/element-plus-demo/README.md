# KVUE × Element Plus

该示例使用 Kotlin/JS 2.5.0、[Maven Central 上的 KVUE 0.0.1](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.1) 和 npm 上的 Element Plus 2.14.7。KVUE 与 KVUI 的版本默认读取 [gradle/kvue.version](../../gradle/kvue.version)。

## 运行正式版

使用 JDK 21，在 KVUE 仓库根目录显式指定正式版。首次构建会自动下载依赖，无需 GitHub 令牌。

```bash
./gradlew -p examples/element-plus-demo -PkvueVersion=0.0.1 jsBrowserDevelopmentRun --continuous
```

Windows PowerShell 下将 `./gradlew` 换为 `.\gradlew.bat`。

打开 [localhost:5173](http://127.0.0.1:5173)。页面包含输入、开关、计数器、进度条，以及通过 props 和事件连接的原生 Kotlin 子组件。

在仓库根目录执行 `./gradlew -p examples/element-plus-demo -PkvueVersion=0.0.1 jsBrowserDistribution` 可生成生产构建，产物位于 `examples/element-plus-demo/build/dist/js/productionExecutable`。

## 测试本地修改

示例优先读取仓库内的 `.gradle/kvue-demo-repository`。\
要验证自己的改动，先[打包本地依赖](../../kvue-gradle-plugin/README.md#local-build)，再去掉上述命令中的 `-PkvueVersion=0.0.1`，让示例跟随仓库版本。\
验证 Central 正式版时，请使用没有同版本本地产物的目录。

## 在 IDEA 中开发

用装有 KVUE 插件的 IDEA 2026.1 至 2026.3 打开本目录并完成 Gradle 同步。可以检查以下功能。

- `Playground.kt` 中的 `ElInput(vModel = name)` 和 `GreetingCard(bindName = name)` 直接绑定可写属性。`ElSwitch(vModel = enabled)` 绑定非空 `Boolean`，更新时按 [JavaScript 真值规则](../../docs/guide/binding.md#boolean-写回规则)写回。
- `src/jsMain/kotlin/demo/GreetingCard.kt`：带 `@Prop` / `@Emit` 的 class 组件，`update:name` 会回写父组件的 name。修改声明后，编辑器会更新对应的 DSL 提示。
- 页面中的 `main`、`div`、`label`、标题和文本使用 `com.IceCreamQAQ.KVUE.kvui.*`，无需维护项目私有 HTML helper。
- 计数器进度使用 `by computed`，说明文字由 `watch(::count)` 更新，可同时观察委托读取、计算缓存和监听回调。
- “聚焦输入框”通过 `ElInputVue.ref()` 调用 Element Plus 的 `focus()`；“调用子组件 greet”调用 Kotlin `@Expose` 方法。
- 加一按钮演示 `.css {}.style {}.onClick {}`，子组件演示 `.ref(greeting).onReset {}`。
- “显示与过渡”使用 `Transition(persisted = true)` 和 `.show(...)` 切换问候卡片，隐藏时保留组件状态与实例引用。
- `kvue.components.json`：从 Element Plus 的 TypeScript 声明批量导入组件。

`exposeGeneratedSources` 没有显式设置：IDEA 插件在同步和执行任务时注入默认关闭，普通终端默认为打开。
首次依赖安装后如第三方提示尚未出现，可使用 **Tools → KVUE → Refresh Component Declarations**。

插件开发者也可以在仓库根目录使用 JDK 25 启动独立 IDEA 实例：

```powershell
.\gradlew.bat -p kvue-idea runIde "--args=F:/path/to/KVUE/examples/element-plus-demo"
```

开发沙箱启动后会重新同步 Gradle，以加载本地仓库中当前版本的运行库。
等待同步和 KVUE 声明分析完成后再检查提示；命令行构建成功并不代表先前打开的 IDEA 已更新自己的库路径。
