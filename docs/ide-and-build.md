# IDE 解析与构建集成

## 两种工程的 IDE 支持

KVUE `0.0.3` 的两种工程共用运行库、KVUI、KSP 处理器和编译器插件。选择编辑器插件时看模块由谁导入。

| 工程 | 构建入口 | IntelliJ IDEA |
| --- | --- | --- |
| [KMP + Gradle](./guide/start.md#在已有工程里使用) | Gradle 从 Maven Central 解析依赖，示例使用 Kotlin 2.5.0 和 KSP 2.3.12 | 安装 KVUE 插件，同步 Gradle 后由 K2 提供编辑期声明 |
| [KJS + Vite](./guide/kjs.md) | `@evil-kt/kjs@0.0.7` 从 `@icecreamqaq/kvue` 读取处理器和插件，使用 Kotlin 2.5.0 和 KSP 2.3.15 | 安装与 CLI 匹配的 kjs 插件，由 npm 包的 `plugins/editor.mjs` 提供 KVUE 声明 |

两个插件可以同时启用。KVUE 插件在同一模块中检测到 kjs 导入的 `.kjs-idea` 源码根和名称以 `kjs /` 开头的模块库时，把声明、诊断和导航交给 kjs。单独放置 `kotlin.json` 不会改变 KMP 模块的分析方式。

KJS 项目缺少声明时，在应用目录运行 `npx kjs env --explain` 核对浏览器环境，再用 `npx kjs deps --explain` 检查 KVUE 是否被加载。下文的 Gradle 配置、兼容矩阵和生成源开关适用于 KMP。

## 每部分的职责

| 部分 | 职责 | 直接依赖 |
| --- | --- | --- |
| `kvue-runtime` | 运行时、注解、Vue 绑定，以及生成实现调用的公共 API | Kotlin/JS、Vue |
| `kvui` | 标准 HTML 元素 DSL、类型化 DOM 属性和事件、原生表单绑定 | runtime、Kotlin DOM API |
| `kvue-diagnostics-core` | JVM 和 Kotlin/JS 共用的组件声明、命名冲突、绑定、取值范围与插槽诊断 | Kotlin 标准库 |
| `kvue-codegen-core` | 组件模型、参数命名、Kotlin 实现和编辑期声明生成、IDEA 数据转换 | KotlinPoet、diagnostics-core |
| `kvue-ksp` | 读取 KSP 符号、解析别名和泛型继承、标记出错成员、写出实际源码 | KSP API、codegen-core、diagnostics-core |
| `kvue-compiler-plugin` 及两个兼容产物 | 读取调用和类型信息，验证通过后展开双向绑定、提取插槽 | 对应版本的 Kotlin IR API、diagnostics-core |
| `tools/js-components`（`:js-component-importer`） | 静态分析第三方 TS/JS；自身维护 Node 分析测试、浏览器接入测试及夹具 | Node.js、TypeScript；测试使用 runtime、kvui、KSP |
| `kvue-gradle-plugin` | 为消费方配置依赖、源码目录和生成任务，并内置 JS 导入器 | Gradle API；消费方提供 Kotlin Gradle / KSP Gradle API |
| `kvue-idea` | 后台分析编辑器源码，发布 K2 虚拟声明，处理更新、导航和旧产物遮蔽 | IntelliJ/Kotlin K2 API、codegen-core；内置 JS 导入器 |
| `kjs/` | 组装 npm 包，对接 Vue 单文件组件、npm 组件、渲染和编辑器 | Maven 构件、kjs、Vue |
| 根项目 | 插件版本、模块声明和各模块 `check` 汇总 | Gradle `base` 插件，无 Kotlin 源集 |
| `examples/element-plus-demo` | 独立演示应用，验证 Maven 依赖接入和生产打包 | 已发布的 KVUE / KVUI、npm Element Plus |

`ComponentModel` 中没有 KSP 符号、PSI、KaType 或 Gradle Project。\
来源位置和符号生命周期由各自适配层管理。\
IDE 与 KSP 调用同一个 `ComponentCodegen`；IDE 仅生成有明确类型的声明及不可执行的占位函数体。

KSP 的预检查覆盖组件声明、构造器以及参与生成的属性、事件、公开成员和插槽。\
未参与生成的动态属性、辅助函数由 Kotlin 编译器检查，
避免合法的 Kotlin/JS `dynamic` 实现细节导致整个组件一直被延后生成。

运行时的实例、props/emits、插槽和绑定行为测试在 `kvue-runtime/src/jsTest`，使用原始节点夹具，测试依赖不指向 KVUI。\
原生 DOM 和表单测试在 `kvui/src/jsTest`；外部组件的解析与挂载测试在 `tools/js-components`。\
三个浏览器测试模块分别配置测试 KSP 和绑定编译器，测试处理器不进入它们的主源码依赖。\
Vue 的异步更新声明 `nextTick` 归入运行时，Webpack 测试配置共享 `gradle/webpack`；根目录没有 `src`。

```mermaid
flowchart LR
    R[runtime]
    U[kvui / HTML 元素] --> R
    K[KSP 适配器] --> C[codegen-core]
    I[IDE 插件] --> C
    C --> D[diagnostics-core]
    K --> D
    P[IR 编译器插件] --> D
    B[Playground] --> D
    K --> F[实际 Kotlin 实现]
    I --> V[仅参与 K2 分析的虚拟声明]
    F --> R
    G[Gradle 插件] -. 配置依赖和任务 .-> K
    G -. 添加运行依赖 .-> R
    G -. generate .-> J[TS/JS 导入器]
    I -. analyze .-> J
    N[KVUE npm 包] --> K
    N --> P
    N --> U
    N --> E[kjs 编辑器适配器]
```

## 编辑器与构建如何共用诊断

`kvue-diagnostics-core` 的规则放在 Kotlin Multiplatform 的 `commonMain` 中。\
KSP、IR 和 IDEA 使用 JVM 产物。\
[Playground](./playground.md) 随文档站构建 Kotlin/JS 产物，切换编译模式时复用同一份规则。

| 规则 | 检查时机 | 报错位置 |
| --- | --- | --- |
| `ComponentDiagnostics` 检查组件、构造器、属性与事件声明、公开成员、插槽结构和名称冲突 | KSP 生成源码前、IDEA 生成虚拟声明前 | KSP 标记对应成员，IDEA 在分析状态里列出问题 |
| `CallDiagnostics` 检查可选属性默认值、绑定目标、回调赋值、JS 取值范围、插槽位置与局部变量捕获 | IR 改写前、IDEA 编辑时 | 编译器报告文件和行列，IDEA 标记相关调用或实参 |

例如，给只读变量绑定 `vModel` 时，K2 和 IR 分别解析变量及 setter 的可见性，交给同一条规则判断。\
KSP 只处理组件声明。\
编辑中尚未解析完成的表达式，可能要到 K2 获得完整类型后才会出现提示。

使用 KVUE Gradle 插件时，Gradle 自动为 KSP 和 IR 解析 `kvue-diagnostics-core`，应用无需在 `jsMain` 添加依赖。\
IDEA 会在同步时读取 KSP 依赖图中生成器和诊断库各自的版本。\
建议统一升级 KVUE。如果手动覆盖版本，需同时检查 KSP 和编译器插件两条类路径。

Playground 在绑定改写前检查编辑器中的原始代码。\
两种模式都能标记简单变量的只读绑定、参数冲突、错误的枚举字面量，以及部分默认值和插槽问题。\
点击提示可选中原始代码。\
浏览器端不会解析完整的类型继承、泛型或跨文件 setter 可见性，项目构建仍提供完整检查。

直接调用 Kotlin 编译器时，需要同时传入与 Kotlin 版本对应的 IR 插件和同版 JVM 诊断 JAR。\
例如，Kotlin 2.5.0 的命令行参数可写成 `-Xplugin=/path/kvue-compiler-plugin-<version>.jar -Xplugin=/path/kvue-diagnostics-core-jvm-<version>.jar`。\
将 `<version>` 替换为所用的 KVUE 版本。\
旧版单 JAR 插件保持原有用法。

## Kotlin 兼容性

新建应用默认使用 Kotlin 2.5.0。已有应用保留自己的 Kotlin 版本即可。\
KVUE 通过 Kotlin Gradle 插件读取编译器版本，按下表加载一个编译器插件。\
三份产物使用相同的 KVUE 版本号。\
未验证的编译器版本会在配置阶段给出可选版本列表。

| 应用 Kotlin 版本 | 自动选择的 artifactId | 消费工程测试使用的 Gradle |
| --- | --- | --- |
| 2.3.21 | `kvue-compiler-plugin-kotlin-2.3.21` | 9.2.1 |
| 2.4.0、2.4.10 | `kvue-compiler-plugin-kotlin-2.4.0` | 9.2.1 |
| 2.4.20、2.4.21、2.5.0 | `kvue-compiler-plugin` | 9.7.1 |

运行库和 KVUI 由 Kotlin 2.3.21 生成 KLIB。\
消费方解析到的 JS 标准库和 DOM 库随应用版本变化。\
KSP 测试基线为 2.3.12。\
IDEA 插件独立适配 261 至 263 系列，应用的 Kotlin 版本与 IDEA 平台版本各自验证。

维护者在 [variant.gradle](../kvue-compiler-plugin/variant.gradle) 为每种编译器 API 分配独立的编译和测试类路径。\
2.3.21 与 2.4.0 的扩展注册接口不同，2.4.20 又改变了 IR 诊断接口。\
早期版本通过诊断文本保留文件、行和列，2.4.20 起使用结构化的源码位置。\
三种构建共享所有转换逻辑和测试。

验证其他版本时，请检查[官方 Gradle 兼容范围](https://kotlinlang.org/docs/gradle-configure-project.html)，再更新 [插件选择规则](../kvue-gradle-plugin/src/main/kotlin/com/IceCreamQAQ/KVUE/gradle/KvueCompilerSubplugin.kt)、消费工程测试和 CI 矩阵。\
验证需同时覆盖生产运行和错误诊断。\
仅编译合法代码无法发现错误报告接口的二进制差异。

## Gradle 插件做了什么

KVUE `0.0.3` 已发布到 Maven Central。\
按[快速开始](./guide/start.md#在已有工程里使用)为插件和项目依赖配置 `mavenCentral()`。\
应用显式启用 Kotlin Multiplatform 和官方 `com.google.devtools.ksp` 插件。\
KVUE 插件不会替应用选择或应用这两个插件。

```kotlin
plugins {
    kotlin("multiplatform") version "2.5.0"
    id("com.google.devtools.ksp") version "2.3.12"
    id("com.icecreamqaq.kvue") version "0.0.3"
}

kotlin { js { browser(); binaries.executable() } }

kvue {
    // version 默认与 com.icecreamqaq.kvue 插件版本相同，运行库、KSP 和编译器插件随之一致，通常无需设置。
    // 默认目标是 js；可指定其他已声明的 Kotlin/JS 目标名称。
    targetName.set("js")
    // 存在 kvue.components.json 时自动使用；也可显式指定其他文件。
    componentsFile.set(layout.projectDirectory.file("kvue.components.json"))
}
```

配置完成后，插件：

1. 向目标 main source set 的 `api` 添加 `com.icecreamqaq.kvue:kvue-runtime`，供应用和公开生成 API 使用。
2. 向对应 `kspJs` / `kspJsTest` 配置添加 `com.icecreamqaq.kvue:kvue-ksp`。\
   `processTests=false` 可关闭测试处理。
3. 有外部组件配置时，注册 `generateKvueJsComponents` / `generateKvueJsTestComponents`，并添加 TypeScript 开发依赖。
4. 根据 `exposeGeneratedSources`，将生成接口及 KVUE 实现加入 source set，或只接入 KSP / Kotlin 编译任务。
5. 连接 npm 准备、接口生成、KSP、必要的源码整理任务与 Kotlin 编译。\
   KSP 任务仍由官方 KSP 插件创建和执行。
6. 声明配置文件、npm 源码/声明、已发现本地输入以及输出目录，支持 up-to-date 判断。\
   报告包含绝对路径，目前未启用跨目录构建缓存。

```text
npm 准备 → generateKvueJsComponents → KSP → Kotlin/JS 编译 → 打包
应用中的 @VueComponent ────────────────↗
```

`addRuntimeDependency` / `addProcessorDependency` 可分别关闭自动依赖。\
`runtimeProject` / `processorProject` / `compilerProject` 用于本仓库的 project 依赖；普通消费方使用默认 Maven 坐标。\
编译器插件默认启用；仅在不使用绑定语法的特殊构建中才需要 `compilerPluginEnabled.set(false)`。\
`testComponentsFile` 可单独配置测试用第三方库。\
一个应用模块当前选择一个 JS 目标。

若要跨仓库测试本地源码，可以在 KVUE 仓库根目录运行以下命令。

```powershell
.\gradlew.bat publishToMavenLocal
.\gradlew.bat -p kvue-gradle-plugin publishToMavenLocal
```

仅在测试本地构建时，才需要在插件和普通依赖的仓库列表中把 `mavenLocal()` 放在 `mavenCentral()` 之前。\
插件包包含 JS 分析脚本，消费方无需复制本仓库的 `tools` 目录。

需要标准 DOM 元素时，在消费方 `jsMain` 中添加
`implementation("com.icecreamqaq.kvue:kvui:0.0.3")`。\
Gradle 插件不会自动添加 UI 包。\
KVUI 的标签是普通编译库声明，无需 KSP 生成或 IDEA 虚拟声明；表单绑定使用相同的二进制 `@VBind` 契约。

## 双向绑定的编译器展开

KSP / IDE 共享的生成器把属性和对应的 update 事件配对。\
例如 `modelValue` + `onUpdateModelValue` 生成 `bindModelValue` 和 `vModel`；\
`visible` + `onUpdateVisible` 生成 `bindVisible`。\
匹配依据是 Vue 的属性名与生成后的事件参数名，支持 `@Emit(name = "update:visible")` 等原生组件声明，也适用于 TS/JS 自动导入的组件。

```kotlin
private var text by ref("")
private var opened by ref(false)

override val body = RenderFun {
    ElInput(vModel = text)
    ElDialog(bindModelValue = opened)
    // 对有 visible / update:visible 的组件：Popup(bindVisible = opened)
}
```

这里直接传属性表达式，无需 `::text` 或手写 getter/setter lambda。\
Kotlin 编译器插件在 IR 阶段把绑定改写为实际参数；对于 ElInput，大致相当于：

```kotlin
ElInput(modelValue = provided(text), onUpdateModelValue = { text = it })
```

编译器保留参数求值顺序。\
`vModel = obtainState().text` 会在该次调用中求值一次 `obtainState()`，回调写回同一个对象。\
局部 `var`、成员属性、顶层属性和委托 `var` 都走实际的 Kotlin 赋值 / setter；没有运行时反射。\
绑定不会把普通 `var` 自动变为 Vue 响应式状态；组件需要随状态变化重新渲染时，仍使用 `ref` 等响应式声明。

构建期检查包括：

- 目标是否可写，setter 在当前位置是否可见。
- update 事件的值能否赋给目标类型。
- 同一属性是否同时使用两个绑定别名，或同时给出绑定与原始 prop / update 回调。
- 必需受控属性是否由直接值或绑定提供。\
  未配对的必需属性仍由 Kotlin 普通必需参数检查。
- 生成的 `bindXxx` / `vModel` 是否与已有参数重名；此类组件声明会在生成时报告冲突。

update 事件至少需要一个值参数。仅第一个值用于写回。\
编译器先代入调用点的泛型实参，再检查事件值能否赋给目标。\
不定参事件的首个值按 `Any?` 检查。\
KVUI 的原生表单由 Vue 的 DOM 指令决定写回值，使用单独的 `nativeDom` 标记。

对于 `vModel` 和 `bindModelValue`，若目标是非空 `Boolean`，编译器会把需要转换的更新值交给 `bindingBooleanValue`，按 JavaScript 真值规则写回。\
其他组件绑定仍然不能把 `Any` 或 `Any?` 直接赋给更窄的类型。\
详见 [Boolean 写回规则](./guide/binding.md#boolean-写回规则)。

```kotlin
// var enabled by ref(true)
ElSwitch(vModel = enabled)
// 展开后
ElSwitch(modelValue = enabled, onUpdateModelValue = { enabled = bindingBooleanValue(it) })
```

常量、`val`、普通函数结果、属性引用、索引表达式与安全调用不能作为绑定目标。\
可以把需要的读写逻辑包装为带 getter/setter 的 Kotlin `var` 属性。

生成入口用二进制保留的 `@VBind`、`@RequiredBindingProp` 和 `@JsDomain` 传递参数约束，消费其他模块中已生成的 API 时也能展开。\
未启用编译器插件时，绑定入口会在运行时报错，普通参数缺少联合类型和字面量检查。\
IDEA 插件通过 K2 读取相同标记，解析实参、类型关系和 setter 可见性，再按 `kvue-diagnostics-core` 的诊断结果标出对应的参数。\
虚拟声明与 KSP 实现使用相同的绑定签名。

字符串候选值检查会沿着局部 `val` 的初始化表达式追踪别名和 `if`、`when` 的每个分支。\
例如，若 `variant` 允许 `"primary"` 和 `"secondary"`，可以先写 `val mode = if (active) "primary" else "secondary"`，再传入 `variant = provided(mode)`。\
对可变变量、委托属性、普通 `String` 形参和函数返回值，诊断会提示无法静态确定取值。\
可以先用 `when` 映射为已知的合法候选值。

## 生成源的可见性开关

```kotlin
kvue {
    exposeGeneratedSources.set(false)
}
```

`true` 把生成源码暴露给 source set / IDE 模型；\
`false` 仍正常生成和编译，但 KVUE 的接口、DSL 实现仅作为构建任务输入，不加入 IDE 源目录。\
main 和启用处理的 test 都采用此设置。

优先级从高到低为：

1. Gradle 属性 `-Pkvue.exposeGeneratedSources=true|false`，也可写在 `gradle.properties`。
2. 显式 DSL 设置 `kvue.exposeGeneratedSources.set(...)`。
3. 用户环境变量 `KVUE_EXPOSE_GENERATED_SOURCES=true|false`。
4. IDEA 操作注入的默认环境变量 `KVUE_EXPOSE_GENERATED_SOURCES_DEFAULT=false`。
5. 内置默认 `true`。

仅接受 `true` / `false`（忽略大小写和两端空白）；非法值会报告配置错误。\
环境变量通过 Gradle Provider API 读取，切换值会使相关配置缓存失效，同一 Gradle daemon 也可以执行不同模式。

| 使用方式 | 默认行为 |
| --- | --- |
| 无 KVUE IDEA 插件 | 暴露生成源，先构建后获得生成 API 提示 |
| 有 KVUE IDEA 插件，通过 IDE 同步或构建 | 不暴露 KVUE 生成源，编辑器使用 K2 虚拟声明 |
| 显式设置 DSL / Gradle 属性 / 用户环境变量 | 按用户设置执行 |
| 外部终端执行 Gradle | 使用该终端环境；不会继承 IDEA 的操作级注入 |

例如，安装 IDEA 插件后仍可用 `kvue { exposeGeneratedSources.set(true) }` 强制暴露。\
临时构建可执行：

```powershell
.\gradlew.bat -Pkvue.exposeGeneratedSources=false check
```

改变开关或安装 / 禁用 IDEA 插件后，需重新同步 Gradle，使 IDEA 更新源目录模型。\
外部终端的构建不会改写 IDEA 已导入的模型。\
旧模型或显式打开开关时，插件继续通过 K2 shadowed scope 避免已接管声明的重复解析。

### KSP 输出隔离

官方 KSP 默认将多个处理器的 Kotlin 输出放在同一目录，因此不能直接隐藏整个 KSP 根目录。\
KVUE Gradle 插件通过处理器参数，把自身生成文件放入该目录下的 `__kvue__/` 子树；未使用 KVUE Gradle 插件时，处理器仍使用标准输出布局。

关闭暴露时，`prepareKvueJsMainSources` / `prepareKvueJsTestSources` 在 KSP 完成后用 Gradle `Sync` 整理源码：

- `build/generated/kvue/build-only/<target>/<compilation>/kvue`：只供 Kotlin 编译任务使用。
- 同级 `other`：保留其他处理器输出，注册到 source set，IDE 仍能提示这些声明。
- 原始 `build/generated/ksp/.../kotlin`：保留 KSP 管理的文件、依赖关联和增量状态，不移动或删除；从该 compilation 的 IDE 源根中移除。
- 外部组件接口：只接入 KSP 输入和 Kotlin 编译输入，生成任务依赖保持完整。

整理任务按子树判断归属，不按文件名后缀猜测；其他处理器即使也生成 `*KVueGenerated.kt` 文件仍可见。\
直接运行 KSP 任务也会触发整理，更新 IDE 可见的其他产物。\
同步会清理已经删除的产物。\
整理目录排除在 KSP 输入外，避免把上一轮输出重新当作输入或造成任务依赖环。

这层集成验证了 Kotlin 2.4.21 / KSP 2.3.12 的普通 `kotlin` 目录注册和 `generatedKotlin` 目录注册两条路径。\
升级 Kotlin/KSP 后需要重跑插件集成测试；这里使用了 KGP 的实验性 `generatedKotlin` API。

## IDEA 插件兼容性

同一个 K2 插件 ZIP 支持 IntelliJ IDEA **2026.1 首发版至 2026.3**，范围为 `261.22158.277` 至 `263.*`。\
使用 JDK 25 运行 Gradle，使用 2026.1 首发 SDK 和 JDK 21 工具链编译插件。\
测试运行在各自的 IDE 环境中。\
普通 KVUE 应用构建使用 JDK 21。

```powershell
# 在仓库根目录运行，JAVA_HOME 指向 JDK 25。
.\gradlew.bat -p kvue-idea test buildPlugin verifyIdeaCompatibility
```

默认由 Gradle 下载下表中的 IDE。\
也可以传入对应版本的本地安装路径，例如 `-PideaHome263=...`。\
macOS 的路径指向应用内的 `Contents` 目录。\
编译基线 `ideaHome` 只使用首发 SDK，换用更高的编译 SDK 可能引入旧版 IDE 无法调用的接口。

| 任务 | 目标 IDEA | 本地路径属性 |
| --- | --- | --- |
| `test` | 2026.1 | `ideaHome` |
| `testIdea261Patch` | 2026.1.5.2 | `ideaHome261Patch` |
| `testIdea262` | 2026.2.3 | `ideaHome262` |
| `testIdea263` | 2026.3 | `ideaHome263` |

`verifyIdeaCompatibility` 汇总上述任务和插件结构、二进制兼容性校验。\
每个测试环境校验实际运行的构建号，防止测试未执行或错误地沿用基线 IDE。\
真实 KLIB 测试默认使用 Kotlin/JS 2.5.0 标准库与 DOM 库。\
用 `-Pkvue.idea.jsVersion=2.3.21` 可复测应用的最低 Kotlin 版本。\
使用 [JetBrains 平台版本表](https://plugins.jetbrains.com/docs/intellij/build-number-ranges.html) 核对版本后再调整范围。

产物为 `kvue-idea/build/distributions/kvue-idea-<版本>.zip`，可通过 IDE 的 **Install Plugin from Disk** 安装。\
先让 IDE 完成正常的 Gradle 同步，以识别运行库和 source set；随后新建、修改组件不需要先运行生成任务。

开发用 `runIde` 会设置 `kvue.development.refreshGradleOnStartup=true`：\
项目受信任且外部项目管理器初始化完成后，重新导入 Gradle 模型，刷新本地仓库的 KLIB 与源码依赖。\
仅替换插件或在终端构建不会更新沙箱里保存的库路径，因此开发版依赖更新后必须完成这次同步。\
安装 ZIP 到普通 IDEA 不会开启该行为，仍由用户正常的 Gradle 同步管理依赖。

Gradle 集成为可选依赖：通过 `GradleExecutionHelperExtension.configureSettings`，在同步模型和执行任务两条路径注入 `KVUE_EXPOSE_GENERATED_SOURCES_DEFAULT=false`。\
只修改当前操作的设置副本，交给 IDEA 合并父进程环境；\
保留已有环境变量、`PATH`、`JAVA_HOME` 和父环境继承选项，不修改系统环境或运行配置。\
显式配置的同名默认变量也会保留。

### IDEA 如何选择项目的 KVUE 版本

在受信任的 Gradle 工程中，修改 KVUE 版本后执行一次 Gradle 同步，然后打开 **Tools → KVUE → Show Analysis Status**。\
每个已识别的编译目标会列出 Gradle 插件版本、声明生成器版本、诊断规则来源和 IR 插件开关。

- 同步时按子项目检查 `com.icecreamqaq.kvue`。\
  对于当前 JS 目标的 main 和启用了 KSP 的 test，分别读取处理器依赖图中 `kvue-ksp` 实际选中的 `kvue-codegen-core`。\
  例如，依赖替换可以让它与 Gradle 插件的版本不同。
- Kotlin 组件和导入的第三方组件使用对应版本的生成器生成编辑器声明。\
  K2 负责解析符号、类型、可见性和源码位置。\
  `kvue-codegen-core` 将这些数据交给 `kvue-diagnostics-core`，由后者决定是否提示、提示内容和严重级别。
- Maven Central 上的 `0.0.1` 已包含声明生成和诊断接口。\
  看到 `0.0.1 adapter` 表示解析到了缺少新版接口的早期构建，可检查本地仓库的优先级。\
  看到 `bundled generator` 时，编辑器使用插件自带的生成器。\
  可以检查同步结果、源目录归属及 JAR 是否存在。\
  协议不兼容时需要更新 IDEA 插件。

### 如何确认当前使用的诊断规则

| 分析状态 | 编辑器使用的规则 |
| --- | --- |
| `project diagnostics v1` | 使用项目规则。`v1` 表示接口版本，独立诊断包的实际版本显示在 `kvue-diagnostics-core` 后面。 |
| `bundled diagnostics` | 使用 IDEA 插件内置的规则。项目生成器缺少诊断接口时，仍可继续生成声明。 |
| `IR off` | 关闭与编译器插件对应的绑定、JS 取值范围、插槽和可选属性提示。组件声明校验仍然有效。 |

例如，未提供默认值的可选属性会在 `property<String>()` 上显示提示。\
如果组件声明本身有问题，例如 `@Emit` 的类型不符合要求，可以在分析状态中查看原因。\
编辑器会跳过该组件的声明，其他组件仍可补全和导航。

诊断接口不兼容或调用失败时，分析状态会显示回退原因。\
只调整现有规则或文案时，升级项目的 KVUE 依赖并同步即可。\
如果新规则需要旧插件无法提供的 K2 信息，还需要更新 IDEA 插件。

项目生成器和诊断规则会在 IDEA 进程内执行。只信任你了解的工程和依赖。\
独立类加载器隔离各版本的类型，不能限制代码的系统访问权限。\
未信任的工程不会加载项目的生成器、诊断规则或运行 Node 导入器。

### 编辑器声明如何更新

插件使用 `KaResolveExtensionProvider` / `KaResolveExtensionFile`。\
Kotlin 语义解析和项目生成器调用均在回调外完成。

1. 在后台 smart read action 中扫描当前 PSI，用 K2 解析注解、委托属性类型、类型别名及已具体化的继承类型。
2. 将类型转换为独立模型，离开读操作后在后台生成声明。\
   快照保存声明和导航信息，不保留项目加载器、KaSymbol 或 KaType。
3. Resolve Extension 回调只读取快照，供正常解析、补全及自动导入使用。
4. 编辑后的 PSI 提交会合并触发刷新；替换虚拟文件前后发布模块状态与 out-of-block 失效事件，使 K2 的文件作用域、参数信息和解析结果一起刷新。
5. `getShadowedScope()` 只遮蔽已接管组件对应的 KVUE 生成文件。\
   文件仍留在磁盘，正常构建输入不变。

参考 [Kotlin Resolve Extension 接口](https://github.com/JetBrains/kotlin/blob/master/analysis/analysis-api/src/org/jetbrains/kotlin/analysis/api/resolve/extensions/KaResolveExtension.kt) 和 [Provider 回调约束](https://github.com/JetBrains/kotlin/blob/master/analysis/analysis-api/src/org/jetbrains/kotlin/analysis/api/resolve/extensions/KaResolveExtensionProvider.kt)。

第三方组件优先使用 `kvue.ide.json` 的显式映射，否则按 Gradle 同步得到的配置文件和源码目录关联。\
缺少映射时，默认读取项目根目录的 `kvue.components.json`，关联到 `src/main/kotlin` 或 `src/jsMain/kotlin` 所属模块。\
已有 npm 依赖是分析外部库的前提；组件分析本身不会执行依赖安装、Gradle 或 KSP。\
分析使用系统 PATH 中的 `node` 和本地 `build/js/node_modules` / `node_modules`，项目须处于 IDE 的 trusted 状态。

多 source set 或自定义路径通过根目录的 `kvue.ide.json` 指定；这些是编辑器配置，不是构建输入：

```json
{
  "nodeExecutable": "node",
  "nodeModules": "build/js/node_modules",
  "imports": [
    { "configuration": "kvue.components.json", "sourceRoots": ["src/main/kotlin"] },
    { "configuration": "tools/js-components/fixtures/components.json", "sourceRoots": ["tools/js-components/src/jsTest/kotlin"] }
  ]
}
```

每组 `sourceRoots` 应明确对应一个已导入的 Kotlin source module，且至少有一个 Kotlin 文件作为模块定位依据。\
路径相对于项目根目录。未配置的选项使用默认值。\
第三方声明更新、配置更新及项目根变化会触发后台分析；普通 Kotlin 编辑复用外部分析缓存。\
Kotlin 与外部库各有独立刷新队列，Node 缺失或外部分析失败不会阻塞原生组件声明。\
`Tools → KVUE` 提供手动刷新和查看诊断。\
未知或尚未解析出的类型会记录诊断，而不是生成猜测的精确签名。

### Ctrl+点击与转到声明

KVUE 的虚拟组件函数、生成的定义对象和导入接口可以直接导航到原始声明：

- Kotlin class 组件回到自己的 class；生成参数仍可导航到对应的 `@Prop` / `@Emit` 属性。
- 第三方组件默认定位到 `.d.ts` 中实际的组件声明；TypeScript checker 会解析重命名、默认导出和转导出链。
- 没有声明或显式选用 JS 源码分析时，定位到 JS/MJS/CJS 中的定义或导出语句。
- 来源失效时依次尝试仍存在的来源文件、JS 模块入口和导入配置。\
  坐标与当前文件内容不一致时只打开文件，不跳到错误的 token。

分析报告以 UTF-16 行列和声明文本记录位置，避免 Windows CRLF 与 IDE 文档 LF 的偏移差异。\
IDE 使用智能范围指针跟踪未保存编辑造成的位置移动；来源文件或位置变化也参与快照与引用缓存失效。\
`GotoDeclarationHandler` 只接管已确认由 KVUE 提供的 Resolve Extension 文件，普通 Kotlin 导航保持原路径。\
导航动作复用缓存的导入结果；Resolve Extension 的来源回调只读取智能指针，不启动 Node 或进行嵌套 Kotlin 分析。\
此功能无需项目生成 KSP 文件，也不要求安装 JavaScript/TypeScript PSI 插件；有文件内容即可定位。

更新插件后重新启动开发 IDE。\
若库声明刚发生变化，可执行 **Tools → KVUE → Refresh Component Declarations**。

只读分析入口也可单独调用：

```powershell
node tools/js-components/generate.cjs --analyze --config tools/js-components/fixtures/components.json --node-modules build/js/node_modules
```

它只向 stdout 输出模型和 schema JSON；IDE 将脚本解包到自身缓存目录，不向项目写入源码。

## 验证与当前范围

- `node kjs/dual.mjs` 在临时目录中编译并运行两个独立工程，对照 Maven 和 npm 中的六个 KVUE 构件、KSP 输出、组件交互与错误诊断。详见[双栈示例](./guide/start.md#对照两种工程)。
- 根目录 `gradlew check`：汇总各库、共享生成器、编译器和导入器模块的检查，根项目自身不编译或运行测试。
- `gradlew :kvue-runtime:jsBrowserTest`：组件实例、props/emits、插槽延迟执行、构造上下文及具名 / 可空绑定。
- `gradlew :kvui:check`：原生 DOM 和表单测试，以及标签声明与 `kvui/tools/generate.cjs` 的一致性检查。
- `gradlew :js-component-importer:check`：Node 中的 TS/JS 静态分析测试、浏览器中的外部组件行为和真实 Element Plus 绑定；所有夹具归入 `tools/js-components/fixtures`。
- 在仓库根目录运行 `./gradlew -p examples/element-plus-demo -PkvueVersion=0.0.3 jsBrowserDistribution`，验证 KSP、Element Plus 组件导入和生产打包。\
  示例优先读取本地开发仓库，找不到对应版本时会从 Maven Central 下载。
- 根项目的 `check` 对三种编译器 API 分别执行绑定、属性与插槽测试，覆盖写回类型、参数求值顺序、接收对象求值、访问权限与错误诊断。
- `gradlew -p kvue-gradle-plugin test validatePlugins`：\
  测试将插件发布到 `build/test-repository`，由独立消费项目加载，检查依赖、源码目录、任务顺序和缺失插件提示；\
  还验证配置优先级、同一 daemon 的环境变化、配置缓存复用、两种 KSP 源目录 API、其他生成器及处理器的接线、切换模式和删除产物。
- `gradlew -p kvue-idea test buildPlugin verifyIdeaCompatibility` 在四个 IDE 环境验证补全、导航、K2 诊断、未保存编辑、真实 KLIB、向导和 Gradle 环境透传。\
  测试还检查 263 仅提供诊断标识符时错误的高亮位置。

本地 IU 262.10968.63 的测试 classpath 中，一个混淆过的 Ultimate 启动扩展被解析成接口；测试启动时只隔离这个无关扩展。\
Kotlin 解析器、Resolve Extension、补全和高亮均使用真实 SDK；插件发行包不包含此测试适配。

插件依赖实验性的 K2 SPI，尚未覆盖其他 IDEA 系列或 Android Studio。\
源码索引暂按项目合并扫描，尚未做细粒度的组件依赖图；大型项目需进一步测量编辑延迟。\
外部库复杂类型和动态 JS 的边界沿用 [TS/JS 导入说明](vue-js-components.md)。\
IDE 声明不进入 Gradle source set，也不替代 KSP 的构建验证；未安装插件时，应用构建链路仍然完整。
