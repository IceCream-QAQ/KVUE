# 快速开始

KVUE 让你用 Kotlin/JS 写 Vue 3 组件。先在[交互示例](../examples.md)里点一下计数器，或者按下方步骤在自己的机器上运行同样的组件。

::: tip 0.0.1 的获取方式
当前可以使用 **GitHub Packages** 或**本地 Maven 仓库**。此版本尚未在 Maven Central 上线。使用 IDEA 向导时，请将默认的 Maven Central 改为上面两种来源之一。
:::

## 选择起点

| 你想做什么 | 建议入口 |
| --- | --- |
| 不配置 GitHub 读取令牌，先看看效果 | [本地运行示例](#本地运行示例) |
| 在 IDEA 中创建新应用 | [用项目向导创建应用](#用项目向导创建应用) |
| 给 Kotlin/JS 工程接入 KVUE | [在已有工程里使用](#在已有工程里使用) |

准备 JDK 21，确保 `JAVA_HOME` 指向它。命令行构建使用项目自带的 Gradle Wrapper。要在 IDEA 中分析第三方 JS 组件，还要确保 IDE 能运行 `node`。

## 本地运行示例

先把 KVUE 的运行库和插件打包到仓库自己的 `.gradle/kvue-demo-repository`。这一步只写本地文件，无需配置发布凭据。

::: code-group

```bash [macOS / Linux]
git clone https://github.com/IceCream-QAQ/KVUE.git
cd KVUE
./gradlew --init-script tools/publish-demo.gradle \
  -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
cd examples/element-plus-demo
./gradlew jsBrowserDevelopmentRun --continuous
```

```powershell [Windows]
git clone https://github.com/IceCream-QAQ/KVUE.git
Set-Location KVUE
.\gradlew.bat --init-script tools/publish-demo.gradle '-Pkvue.exposeGeneratedSources=true' `
  publishAllPublicationsToKvueDemoRepository `
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
Set-Location examples/element-plus-demo
.\gradlew.bat jsBrowserDevelopmentRun --continuous
```

:::

打开 [localhost:5173](http://127.0.0.1:5173)。修改 `src/jsMain/kotlin/demo/Playground.kt` 中的一段文字并保存，等待 Gradle 重新构建。你也可以[直接阅读示例代码](https://github.com/IceCream-QAQ/KVUE/tree/master/examples/element-plus-demo)。

## 用项目向导创建应用

1. 打开 [KVUE 的 GitHub Actions](https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml)，选择对应版本的一次成功构建，下载 `kvue-idea-<提交号>` 附件。
2. 解开外层压缩包。在 IDEA 的插件设置中选择 **Install Plugin from Disk**，安装里面的 `kvue-idea-<版本>.zip`。分支测试包的版本带有 `-SNAPSHOT`，例如 `0.0.1-SNAPSHOT`。
3. 选择 **新建项目 → KVUE**，先试用 KVUI 模板。已完成上一步本地打包时，仓库目录选 `KVUE/.gradle/kvue-demo-repository`，版本选本地构建的 `0.0.1`。使用 GitHub Packages 测试包时，选择对应的快照版本并按下方说明配置读取凭据。
4. 等待 Gradle 同步，运行 **KVUE 开发服务器**。打开 `App.kt`，试着修改问候语。

需要 IntelliJ IDEA 2026.1 至 2026.3、Kotlin K2 及内置 Gradle 插件。详细选项见[新建工程指南](../new-project.md)。

## 在已有工程里使用

如果选择 GitHub Packages，在当前终端或 IDE 的启动环境中配置 `GITHUB_ACTOR` 和 `GITHUB_TOKEN`。令牌使用带 `read:packages` 权限的 classic PAT，别把它写进项目文件。

在 `settings.gradle.kts` 的两个仓库列表中都加入 KVUE 的仓库。第一个解析插件，第二个解析组件库及编译器依赖。如果项目在 `build.gradle.kts` 中单独管理仓库，请将普通依赖仓库配置放在实际生效的位置。

```kotlin [settings.gradle.kts]
pluginManagement {
    repositories {
        maven {
            url = uri("https://maven.pkg.github.com/icecream-qaq/kvue")
            credentials {
                username = providers.environmentVariable("GITHUB_ACTOR").orNull
                password = providers.environmentVariable("GITHUB_TOKEN").orNull
            }
            content { includeGroup("com.icecreamqaq.kvue") }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        maven {
            url = uri("https://maven.pkg.github.com/icecream-qaq/kvue")
            credentials {
                username = providers.environmentVariable("GITHUB_ACTOR").orNull
                password = providers.environmentVariable("GITHUB_TOKEN").orNull
            }
            content { includeGroup("com.icecreamqaq.kvue") }
        }
        mavenCentral()
    }
}
```

使用本地仓库时，将两个 `maven { … }` 分别替换为指向本地目录的 `maven { url = uri("/path/to/KVUE/.gradle/kvue-demo-repository") }`，保留其他仓库。

在 `build.gradle.kts` 中启用 Kotlin Multiplatform、KSP 和 KVUE，再添加标准元素库 KVUI。KVUE 插件会自动添加运行库、处理器和与 Kotlin 版本匹配的编译器插件。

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
        implementation("com.icecreamqaq.kvue:kvui:0.0.1")
    }
}
```

下一步[编写并挂载第一个组件](./components.md)。已有工程可以先查看 [Kotlin 兼容性](../ide-and-build.md#kotlin-兼容性)，无需为示例强制升级 Kotlin。
