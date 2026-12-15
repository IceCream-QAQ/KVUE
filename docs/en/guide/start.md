# Quick start

KVUE lets you build Vue 3 applications in Kotlin/JS. Try the [interactive examples](../examples.md), run the Element Plus app from source or add KVUE to your own project.

::: tip Getting version 0.0.1
Use **GitHub Packages** or a **local Maven repository** for KVUE 0.0.1. This version is not available from Maven Central. In the IDEA wizard, change the default repository to one of these two options.
:::

Set `JAVA_HOME` to **JDK 21**. The repository includes the Gradle wrapper. To analyze JavaScript components in IntelliJ IDEA, make sure the IDE can also run `node`.

## Run the demo locally

Build the KVUE libraries and Gradle plugin into `.gradle/kvue-demo-repository` inside the checkout. The demo uses this directory, so you can run it without GitHub credentials.

::: code-group

```bash [macOS / Linux]
git clone https://github.com/IceCream-QAQ/KVUE.git
cd KVUE
./gradlew --init-script tools/publish-demo.gradle \
  -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
./gradlew -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

```powershell [Windows]
git clone https://github.com/IceCream-QAQ/KVUE.git
Set-Location KVUE
.\gradlew.bat --init-script tools/publish-demo.gradle `
  '-Pkvue.exposeGeneratedSources=true' `
  publishAllPublicationsToKvueDemoRepository `
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
.\gradlew.bat -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

:::

Open [localhost:5173](http://127.0.0.1:5173). Change some text in `examples/element-plus-demo/src/jsMain/kotlin/demo/Playground.kt` and save the file. Gradle rebuilds the [demo app](https://github.com/IceCream-QAQ/KVUE/tree/master/examples/element-plus-demo) automatically.

## Create an app in IntelliJ IDEA

1. Open [KVUE builds on GitHub Actions](https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml). From a successful build, download the `kvue-idea-<commit>` artifact.
2. Extract the outer archive. Under **Settings → Plugins → Install Plugin from Disk**, select the inner `kvue-idea-<version>.zip`. Branch builds use a snapshot version such as `0.0.1-SNAPSHOT`.
3. Choose **New Project → KVUE** and the KVUI template. For the local demo build, select its `.gradle/kvue-demo-repository` directory and version `0.0.1`. To use a snapshot from GitHub Packages, select the matching snapshot version and configure the credentials below.
4. Wait for Gradle sync, run **KVUE 开发服务器** (the development server) and edit `App.kt`.

The plugin supports IntelliJ IDEA 2026.1 through 2026.3 with Kotlin K2 and the bundled Gradle plugin. See [Create an IDEA project](../new-project.md) for template and repository options.

## Add KVUE to an existing project

For GitHub Packages, set `GITHUB_ACTOR` to your GitHub username and `GITHUB_TOKEN` to a classic personal access token with `read:packages` permission. Keep both in your shell or IDE environment. Never commit the token.

Gradle resolves plugins and ordinary dependencies separately. Add the repository to both lists in `settings.gradle.kts`. If your project declares dependency repositories in the module build script, put the second repository there.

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

For a local build, replace **both** `maven { … }` blocks with the following entry. Adjust the path to your checkout and keep the other repositories.

```kotlin
maven { url = uri("/path/to/KVUE/.gradle/kvue-demo-repository") }
```

Apply the Kotlin Multiplatform, KSP and KVUE plugins. Add KVUI for typed HTML elements. KVUE supplies the runtime, processor and compiler plugin automatically.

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
