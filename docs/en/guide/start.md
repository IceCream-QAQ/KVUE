# Quick start

[KVUE 0.0.1 is available from Maven Central](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvue-runtime/0.0.1). You can use the release without a GitHub token or a local publication. Try the [interactive examples](../examples.md), [create an app in IntelliJ IDEA](#create-an-app-in-intellij-idea) or [add KVUE to an existing project](#add-kvue-to-an-existing-project).

Set `JAVA_HOME` to **JDK 21**. The repository includes the Gradle wrapper. To analyze JavaScript components in IntelliJ IDEA, make sure the IDE can also run `node`.

## Run the demo locally

Check out the `v0.0.1` tag and run the Element Plus app from the repository root. Gradle downloads KVUE, KVUI and the required npm packages on the first build.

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

Open [localhost:5173](http://127.0.0.1:5173). Change some text in [Playground.kt](https://github.com/IceCream-QAQ/KVUE/blob/v0.0.1/examples/element-plus-demo/src/jsMain/kotlin/demo/Playground.kt) and save it. Gradle rebuilds the demo automatically.

## Create an app in IntelliJ IDEA

1. Download the `kvue-idea-<commit>` artifact from the [GitHub Actions build for `v0.0.1`](https://github.com/IceCream-QAQ/KVUE/actions/runs/49692772478). If the artifact has expired, [build the IDEA plugin](../ide-and-build.md#idea-compatibility) from that tag.
2. Extract the outer archive. Under **Settings → Plugins → Install Plugin from Disk**, select the inner `kvue-idea-0.0.1.zip`.
3. Choose **New Project → KVUE** and the KVUI template. Select version `0.0.1` and **Maven Central**. These are the defaults in the release plugin.
4. Wait for Gradle sync, run **KVUE 开发服务器** (the development server) and edit `App.kt`.

The plugin supports IntelliJ IDEA 2026.1 through 2026.3 with Kotlin K2 and the bundled Gradle plugin. See [Create an IDEA project](../new-project.md) for template and repository options.

## Add KVUE to an existing project

Gradle resolves plugins and ordinary dependencies separately. Include `mavenCentral()` in both repository lists in `settings.gradle.kts` so Gradle can find the [KVUE plugin marker](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/com.icecreamqaq.kvue.gradle.plugin/0.0.1) and the libraries. Keep `gradlePluginPortal()` for other plugins.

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

Apply the Kotlin Multiplatform, KSP and KVUE plugins. KVUE supplies the runtime, processor and compiler plugin automatically. The example adds [KVUI](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvui/0.0.1) for typed HTML elements. `kvue.version.get()` keeps it on the same version as the plugin.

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

Now [write and mount your first component](./components.md). If your app already uses a different Kotlin version, check the [compatibility table](../ide-and-build.md#kotlin-compatibility) before changing it.

## Test development builds

The development version on `master` is `0.0.2`. Keep the `0.0.1` configuration above for the Maven Central release.

- **GitHub Packages** hosts development snapshots with a `-SNAPSHOT` suffix. See the [Gradle plugin guide](https://github.com/IceCream-QAQ/KVUE/blob/master/kvue-gradle-plugin/README.md#github-packages) for repository and credential settings.
- **Local Maven repository** lets you test your own changes. After you run the following command from the KVUE checkout, the demo prefers matching artifacts in `.gradle/kvue-demo-repository` over Maven Central.

```bash
./gradlew --init-script tools/publish-demo.gradle \
  -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
```

Use a fresh checkout to test the published version again.
