# 快速开始

[KVUE 0.0.1 已发布到 Maven Central](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.1)。正式版无需 GitHub 令牌，也无需先在本地打包。想先看看效果，可以试试[交互示例](../examples.md)。

## 选择起点

| 你想做什么 | 建议入口 |
| --- | --- |
| 体验包含输入框、开关和对话框的应用 | [本地运行示例](#本地运行示例) |
| 在 IDEA 中创建新应用 | [用项目向导创建应用](#用项目向导创建应用) |
| 给 Kotlin/JS 工程接入 KVUE | [在已有工程里使用](#在已有工程里使用) |

准备 JDK 21，确保 `JAVA_HOME` 指向它。命令行构建使用项目自带的 Gradle Wrapper。要在 IDEA 中分析第三方 JS 组件，还要确保 IDE 能运行 `node`。

## 本地运行示例

从 `v0.0.1` 标签检出示例，在仓库根目录运行以下命令。首次构建时，Gradle 会下载 KVUE、KVUI 和示例所需的 npm 依赖。

::: code-group

```bash [macOS / Linux]
git clone --branch v0.0.1 --depth 1 https://github.com/IceCream-QAQ/KVUE.git
cd KVUE
./gradlew -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

```powershell [Windows]
git clone --branch v0.0.1 --depth 1 https://github.com/IceCream-QAQ/KVUE.git
Set-Location KVUE
.\gradlew.bat -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

:::

打开 [localhost:5173](http://127.0.0.1:5173)。修改 [Playground.kt](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.1/examples/element-plus-demo/src/jsMain/kotlin/demo/Playground.kt) 中的一段文字并保存，等待 Gradle 自动重新构建。

## 用项目向导创建应用

1. 从 [`v0.0.1` 的 GitHub Actions 构建](https://github.com/IceCream-QAQ/KVUE/actions/runs/49692772478)下载 `kvue-idea-<提交号>` 附件。若附件已过期，可以从该标签[构建 IDEA 插件](../ide-and-build.md#idea-插件兼容性)。
2. 解开外层压缩包。在 IDEA 的插件设置中选择 **Install Plugin from Disk**，安装里面的 `kvue-idea-0.0.1.zip`。
3. 选择 **新建项目 → KVUE** 和 KVUI 模板，将 **KVUE 版本** 设为 `0.0.1`，**依赖仓库** 选择 **Maven Central**。正式版插件默认使用这组设置。
4. 等待 Gradle 同步，运行 **KVUE 开发服务器**。打开 `App.kt`，试着修改问候语。

需要 IntelliJ IDEA 2026.1 至 2026.3、Kotlin K2 及内置 Gradle 插件。详细选项见[新建工程指南](../new-project.md)。

## 在已有工程里使用

Gradle 分开解析插件和普通依赖。在 `settings.gradle.kts` 的两个仓库列表中都加入 `mavenCentral()`，让 Gradle 能找到 [KVUE 插件标记](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/com.icecreamqaq.kvue.gradle.plugin/0.0.1)和运行库。保留 `gradlePluginPortal()` 以解析其他插件。

```kotlin [settings.gradle.kts]
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
```

如果模块在 `build.gradle.kts` 中自行声明了依赖仓库，也请在该模块的 `repositories` 中加入 `mavenCentral()`。

在 `build.gradle.kts` 中启用 Kotlin Multiplatform、KSP 和 KVUE。KVUE 会自动添加运行库、处理器和匹配的编译器插件。示例显式添加 [KVUI](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvui/0.0.1)，通过 `kvue.version.get()` 跟随 KVUE 插件版本。

```kotlin [build.gradle.kts]
plugins {
    kotlin("multiplatform") version "2.5.0"
    id("com.google.devtools.ksp") version "2.3.12"
    id("com.icecreamqaq.kvue") version "0.0.1"
}

kotlin {
    js {
        browser { commonWebpackConfig { outputFileName = "app.js" } }
        binaries.executable()
    }
    sourceSets.jsMain.dependencies {
        implementation("com.icecreamqaq.kvue:kvui:${kvue.version.get()}")
    }
}
```

下一步[编写并挂载第一个组件](./components.md)。已有工程可以先查看 [Kotlin 兼容性](../ide-and-build.md#kotlin-兼容性)。

## 测试开发版本

当前 `master` 的开发版本为 `0.0.2`。使用 Maven Central 正式版时，保留上面的 `0.0.1` 配置。

- **GitHub Packages** 提供带 `-SNAPSHOT` 后缀的开发快照。仓库和读取凭据的配置见 [Gradle 插件指南](https://github.com/IceCream-QAQ/KVUE/blob/master/kvue-gradle-plugin/README.md#github-packages)。
- **本地 Maven 仓库** 适合测试自己修改的源码。在 KVUE 仓库根目录执行下方命令后，示例会优先使用 `.gradle/kvue-demo-repository` 里的同版本产物。

```bash
./gradlew --init-script tools/publish-demo.gradle \
  -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
```

若想重新验证 Central 上的正式版，可以在新检出的目录中运行示例。
