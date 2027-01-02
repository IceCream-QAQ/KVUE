<script setup>
import InstallCommands from '../.vitepress/theme/InstallCommands.vue'
</script>

# 快速开始

KVUE `0.0.3` 已发布到 [Maven Central](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.3) 和 [npm](https://www.npmjs.com/package/@icecreamqaq/kvue/v/0.0.3)。选用项目已有的构建工具即可。想先看看效果，可以试试[交互示例](../examples.md)。

## 选择起点

| 工程 | 接入方式 | 第一步 |
| --- | --- | --- |
| **KMP** · Kotlin Multiplatform 的 JS 目标 | Gradle 插件 `com.icecreamqaq.kvue` 和 Maven 依赖 | [在已有工程里使用](#在已有工程里使用)或[用 IDEA 向导新建](#用项目向导创建应用) |
| **KJS** · Vue 3 和 Vite | `@evil-kt/kjs@0.0.7` 和 `@icecreamqaq/kvue@0.0.3` | [快捷安装](#kjs-快捷安装)或[查看完整配置](./kjs.md) |

两条路径都编译到 JavaScript，共用 `@VueComponent`、`RenderFun` 和 KVUI。也可以[对照两种工程](#对照两种工程)运行同一份源码。

## KJS 快捷安装

在已有的 Vue 3 + Vite 项目中，用 Node.js 22.14+ 运行以下两条命令。第一条安装 kjs 开发工具，第二条安装 KVUE 和内置的 KVUI。

<InstallCommands />

接下来[配置浏览器环境和 Vite 插件](./kjs.md#配置浏览器环境和-vite-插件)，再[挂载计数器](./kjs.md#挂载计数器)。

## 用项目向导创建应用

以下步骤适用于 **KMP + Gradle**。将 `JAVA_HOME` 指向 JDK 21，命令行构建使用项目自带的 Gradle Wrapper。要在 IDEA 中分析第三方 JS 组件，还要确保 IDE 能运行 `node`。

1. 打开 IDEA 的 **设置 → 插件 → Marketplace**，搜索并安装 [KVUE](https://plugins.jetbrains.com/plugin/37402-kvue)。
2. 选择 **新建项目 → KVUE** 和 KVUI 模板，将 **KVUE 版本** 设为 `0.0.3`，**依赖仓库** 选择 **Maven Central**。
3. 等待 Gradle 同步，运行 **KVUE 开发服务器**。\
   打开 `App.kt`，试着修改问候语。

需要 IntelliJ IDEA 2026.1 至 2026.3、Kotlin K2 及内置 Gradle 插件。\
详细选项见[新建工程指南](../new-project.md)。

也可从 [v0.0.3 的 GitHub Actions 构建](https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml)下载插件附件，解压后在 IDEA 中选择 **Install Plugin from Disk** 安装 `kvue-idea-0.0.3.zip`。附件过期后可从该标签[构建插件](../ide-and-build.md#idea-插件兼容性)。

## 在已有工程里使用

Gradle 分开解析插件和项目依赖。在 `settings.gradle.kts` 的两个仓库列表中都加入 `mavenCentral()`，从 Maven Central 获取 [KVUE 插件标记](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/com.icecreamqaq.kvue.gradle.plugin/0.0.3)、运行库、KSP 处理器和编译器插件。保留 `gradlePluginPortal()` 供其他插件使用。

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

在 `build.gradle.kts` 中启用 Kotlin Multiplatform、KSP 和 KVUE。\
KVUE 会自动添加运行库、处理器和匹配的编译器插件。\
示例显式添加 [KVUI](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvui/0.0.3)，通过 `kvue.version.get()` 跟随 KVUE 插件版本。

```kotlin [build.gradle.kts]
plugins {
    kotlin("multiplatform") version "2.5.0"
    id("com.google.devtools.ksp") version "2.3.12"
    id("com.icecreamqaq.kvue") version "0.0.3"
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

下一步[编写并挂载第一个组件](./components.md)。\
已有工程可以先查看 [Kotlin 兼容性](../ide-and-build.md#kotlin-兼容性)。

## 对照两种工程

想对照 KMP 和 KJS 下的泛型组件、作用域插槽和 Vue Ref，可以用 JDK 21、Node.js 24 和 npm 在 [KVUE 源码](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3)根目录执行以下命令。目标目录须尚不存在。

```sh
node kjs/dual.mjs --consumers ../kvue-consumers
```

脚本从当前源码构建 Maven 和 npm 包，再编译并验证两个独立项目。两边都使用 [RowPicker.kt](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/src/shared/RowPicker.kt)，可以对照同一行数据如何传给事件和插槽。

- `../kvue-consumers/kmp` 使用 Gradle 和本地 Maven 仓库，在 Node.js 和 jsdom 中验证组件。要用浏览器开发 KMP 应用，沿用上文的 `browser` 配置。
- `../kvue-consumers/app` 使用 npm 和 Vite。进入该目录，执行 `npm run dev` 即可交互。

日常接入直接安装正式版即可。修改框架源码后，可用 [双栈构建脚本](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/README.md)单独打包或验证本地改动。
