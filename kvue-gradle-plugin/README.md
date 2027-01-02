# KVUE Gradle plugin

The `com.icecreamqaq.kvue` plugin configures a Kotlin Multiplatform module to build Vue 3 components for a Kotlin/JS target. It adds the KVUE runtime, registers the KSP processor and selects the KVUE compiler plugin for your Kotlin version. It can also generate typed Kotlin bindings for JavaScript and TypeScript components.

[KVUE overview](../README.en.md) · [Example app](../examples/element-plus-demo/) · [Plugin source](src/main/) · [中文指南](../docs/ide-and-build.md#gradle-插件做了什么)

## Requirements

Use **JDK 21** to run Gradle. Apply Kotlin Multiplatform and the official KSP plugin explicitly. The example uses KSP **2.3.12**. The [consumer tests](../tools/kotlin-compatibility/) cover the following combinations.

| Kotlin Gradle plugin | Gradle |
| --- | --- |
| 2.3.21, 2.4.0, 2.4.10 | 9.2.1 |
| 2.4.20, 2.4.21, 2.5.0 | 9.7.1 |

Each module selects one Kotlin/JS target. An unrecognized compiler version stops configuration and lists the supported versions.

## Choose a repository

### Maven Central

[KVUE 0.0.3](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-gradle-plugin/0.0.3) is available from Maven Central. Include `mavenCentral()` in both repository lists for the [plugin marker](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/com.icecreamqaq.kvue.gradle.plugin/0.0.3), runtime, processor and compiler plugin. No GitHub credentials or local publication are needed. Projects using npm can follow the [KJS and Vite guide](../docs/en/guide/kjs.md).

**`settings.gradle.kts`**

```kotlin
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

rootProject.name = "kvue-greeting"
```

If your module declares its own dependency repositories, include `mavenCentral()` there as well.

## Add the plugin to a project

Use the project settings above and a Gradle 9.7.1 wrapper. The optional KVUI library supplies the HTML helpers used in this example. `kvue.version` defaults to the Gradle plugin version, so all KVUE artifacts stay in sync.

**`build.gradle.kts`**

```kotlin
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

**`src/jsMain/kotlin/demo/Main.kt`**

```kotlin
package demo

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.createApp
import com.IceCreamQAQ.KVUE.kvui.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun

@VueComponent
class Greeting : Component() {
    private var name by ref("Kotlin")

    override val body = RenderFun {
        input(vModel = name, placeholder = "Your name")
        span { text("Hello, $name!") }
    }
}

fun main() {
    createApp(GreetingVue.definition).mount("#app")
}
```

**`src/jsMain/resources/index.html`**

```html
<!doctype html>
<html lang="en">
  <head><meta charset="utf-8"><title>KVUE greeting</title></head>
  <body>
    <div id="app"></div>
    <script src="app.js"></script>
  </body>
</html>
```

Run `./gradlew compileKotlinJs` to generate `GreetingVue` with KSP and compile the component. Then run `./gradlew jsBrowserDevelopmentRun --continuous` and open the URL Gradle prints. Type your name in the input to update the greeting. For a production bundle, run `./gradlew jsBrowserDistribution`.

## Development builds

### GitHub Packages

The `master` workflow publishes snapshots to GitHub Packages. To test one, change the KVUE plugin version to the published snapshot, such as `0.0.3-SNAPSHOT`. The KVUI dependency above follows that version automatically.

Set `GITHUB_ACTOR` to your GitHub username and `GITHUB_TOKEN` to a classic personal access token with `read:packages` access. Keep the token outside the repository. Add this block to both repository lists in `settings.gradle.kts` for snapshots only.

```kotlin
maven {
    url = uri("https://maven.pkg.github.com/icecream-qaq/kvue")
    credentials {
        username = providers.environmentVariable("GITHUB_ACTOR").orNull
        password = providers.environmentVariable("GITHUB_TOKEN").orNull
    }
    content { includeGroup("com.icecreamqaq.kvue") }
    mavenContent { snapshotsOnly() }
}
```

### Local build

To test changes from a KVUE checkout, run these tasks at its root.

```bash
./gradlew --init-script tools/publish-demo.gradle \
  -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
```

The [Element Plus demo](../examples/element-plus-demo/) checks `.gradle/kvue-demo-repository` before Maven Central. For a separate application, add the following entry **before** `mavenCentral()` in both repository lists and substitute the absolute path to your checkout.

```kotlin
maven { url = uri("/path/to/KVUE/.gradle/kvue-demo-repository") }
```

## Configure generation

Most projects can omit the `kvue` block. The following choices are independent.

| Setting | Default | Effect |
| --- | --- | --- |
| `targetName` | `"js"` | Selects an existing Kotlin/JS target by name. |
| `processTests` | `true` | Also configures KSP for the test compilation. |
| `componentsFile` | `kvue.components.json` if present | Enables binding generation for third-party components in main sources. |
| `testComponentsFile` | Unset | Enables separate component imports for tests. |
| `exposeGeneratedSources` | `true` in a plain shell | Exposes generated sources to the IDE. The KVUE IDEA plugin can supply a different default. Override with `-Pkvue.exposeGeneratedSources=true` or `false`. |
| `addRuntimeDependency`, `addProcessorDependency` | `true` | Set either to `false` if you supply the corresponding dependency yourself. |
| `compilerPluginEnabled` | `true` | Enables compiler checks and transformations for bindings and slots. |

For example, to skip test processing and use a custom import file, add this to `build.gradle.kts`.

```kotlin
kvue {
    processTests.set(false)
    componentsFile.set(layout.projectDirectory.file("widgets.json"))
}
```

For third-party components, declare the npm dependency in `jsMain` and list the module and exports in your import file. The plugin bundles the importer, adds TypeScript and runs `generateKvueJsComponents` after npm installation and before `kspKotlinJs`. See the [Element Plus build](../examples/element-plus-demo/build.gradle.kts), [import file](../examples/element-plus-demo/kvue.components.json) and [import guide](../docs/en/vue-js-components.md).

## Troubleshooting

- **Plugin not found** — Check `pluginManagement.repositories` and the plugin ID, including the lowercase spelling.
- **Runtime or processor not found** — Check the repositories used by the module and confirm they contain the same KVUE version as the plugin.
- **Unresolved `GreetingVue`** — Run `./gradlew kspKotlinJs` and fix the first reported declaration error. Kotlin imports start with `com.IceCreamQAQ.KVUE`.
- **No import task** — Check the location of `kvue.components.json` or set `componentsFile` explicitly. A project with no external components needs no import task.

[Report an issue](https://github.com/IceCream-QAQ/KVUE/issues) with the JDK, Gradle, Kotlin, KSP and KVUE versions and a small reproducer. This plugin is distributed under the [Apache License 2.0](../LICENSE).
