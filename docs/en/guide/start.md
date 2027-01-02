<script setup>
import InstallCommands from '../../.vitepress/theme/InstallCommands.vue'
</script>

# Quick start

KVUE `0.0.3` is available on [Maven Central](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.3) and [npm](https://www.npmjs.com/package/@icecreamqaq/kvue/v/0.0.3). Use your project's build tool or try the [interactive examples](../examples.md) first.

## Choose a starting point

| Project | Dependencies | First step |
| --- | --- | --- |
| **KMP** · Kotlin Multiplatform JS target | The `com.icecreamqaq.kvue` Gradle plugin and Maven artifacts | [Configure Gradle](#add-kvue-to-an-existing-project) or [use the IDEA wizard](#create-an-app-in-intellij-idea) |
| **KJS** · Vue 3 and Vite | `@evil-kt/kjs@0.0.7` and `@icecreamqaq/kvue@0.0.3` | [Quick install](#kjs-quick-install) or [full setup](./kjs.md) |

Both paths compile to JavaScript and share `@VueComponent`, `RenderFun` and KVUI. You can also [try the same source on both stacks](#compare-the-two-projects).

## KJS quick install

In an existing Vue 3 and Vite project, run these commands with Node.js 22.14+. The first installs kjs as a development tool. The second installs KVUE, including KVUI.

<InstallCommands />

Next, [configure the browser environment and Vite plugins](./kjs.md#configure-the-browser-environment-and-vite-plugins), then [mount the counter](./kjs.md#mount-the-counter).

## Create an app in IntelliJ IDEA

The following steps use **KMP with Gradle**. Set `JAVA_HOME` to JDK 21 and use your project's Gradle Wrapper for command-line builds. To analyze third-party JavaScript components in IntelliJ IDEA, make sure the IDE can run `node`.

1. Open **Settings → Plugins → Marketplace** and install [KVUE](https://plugins.jetbrains.com/plugin/37402-kvue).
2. Choose **New Project → KVUE** and the KVUI template. Select version `0.0.3` and **Maven Central**.
3. Wait for Gradle sync to finish, then run **KVUE 开发服务器** (the development server).\
   Open `App.kt` and try changing the greeting.

The plugin supports IntelliJ IDEA 2026.1 through 2026.3 with Kotlin K2 and the bundled Gradle plugin.\
See [Create an IDEA project](../new-project.md) for template and repository options.

You can also download the plugin artifact from the [v0.0.3 GitHub Actions build](https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml). Extract it and use **Install Plugin from Disk** to install `kvue-idea-0.0.3.zip`. If the artifact has expired, [build the plugin](../ide-and-build.md#idea-compatibility) from that tag.

## Add KVUE to an existing project

Gradle resolves plugins and project dependencies separately. In `settings.gradle.kts`, add `mavenCentral()` to both repository lists for the [KVUE plugin marker](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/com.icecreamqaq.kvue.gradle.plugin/0.0.3), runtime, KSP processor and compiler plugin. Keep `gradlePluginPortal()` for other plugins.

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

If your module declares dependency repositories in `build.gradle.kts`, include `mavenCentral()` there as well.

Apply the Kotlin Multiplatform, KSP and KVUE plugins.\
KVUE supplies the runtime, processor and compiler plugin automatically.\
The example adds [KVUI](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvui/0.0.3) for typed HTML elements.\
`kvue.version.get()` keeps it on the same version as the plugin.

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

Now [write and mount your first component](./components.md).\
If your app already uses a different Kotlin version, check the [compatibility table](../ide-and-build.md#kotlin-compatibility) before changing it.

## Compare the two projects

To compare generic components, scoped slots and Vue refs, use JDK 21, Node.js 24 and npm. Run this command from the [KVUE source checkout](https://github.com/IceCream-QAQ/KVUE/tree/v0.0.3). Choose a destination that does not exist yet.

```sh
node kjs/dual.mjs --consumers ../kvue-consumers
```

The script builds Maven and npm packages from your checkout, then compiles and verifies two independent projects. Both use [RowPicker.kt](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/demo/app/src/shared/RowPicker.kt) so you can follow the same row through events and slots.

- `../kvue-consumers/kmp` uses Gradle and a local Maven repository. It tests components in Node.js with jsdom. For a KMP browser app, use the `browser` configuration above.
- `../kvue-consumers/app` uses npm and Vite. Run `npm run dev` in that directory to try the app.

For application development, install the published packages directly. To test changes to the framework, see the [local build instructions](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.3/kjs/README.md).
