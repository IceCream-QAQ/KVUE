# Quick start

Try the [interactive examples](../examples.md) to see KVUE in action.

## Choose a starting point

| What you want to do | Where to start |
| --- | --- |
| Create a new app in IntelliJ IDEA | [Use the project wizard](#create-an-app-in-intellij-idea) |
| Use KVUE in an existing Kotlin/JS project | [Configure Gradle](#add-kvue-to-an-existing-project) |

Set `JAVA_HOME` to **JDK 21**.\
Use your project's Gradle Wrapper for command-line builds.\
To analyze third-party JavaScript components in IntelliJ IDEA, make sure the IDE can run `node`.

## Create an app in IntelliJ IDEA

1. Download the `kvue-idea-<commit>` artifact from the [GitHub Actions build for `v0.0.1`](https://github.com/IceCream-QAQ/KVUE/actions/runs/49692772478).\
   If the artifact has expired, [build the IDEA plugin](../ide-and-build.md#idea-compatibility) from that tag.
2. Extract the outer archive.\
   Under **Settings → Plugins → Install Plugin from Disk**, select the inner `kvue-idea-0.0.1.zip`.
3. Choose **New Project → KVUE** and the KVUI template.\
   Select version `0.0.1` and **Maven Central**.\
   These are the defaults in the release plugin.
4. Wait for Gradle sync to finish, then run **KVUE 开发服务器** (the development server).\
   Open `App.kt` and try changing the greeting.

The plugin supports IntelliJ IDEA 2026.1 through 2026.3 with Kotlin K2 and the bundled Gradle plugin.\
See [Create an IDEA project](../new-project.md) for template and repository options.

## Add KVUE to an existing project

Gradle resolves plugins and ordinary dependencies separately.\
Include `mavenCentral()` in both repository lists in `settings.gradle.kts` so Gradle can find the [KVUE plugin marker](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/com.icecreamqaq.kvue.gradle.plugin/0.0.1) and the libraries.\
Keep `gradlePluginPortal()` for other plugins.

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
The example adds [KVUI](https://central.sonatype.com/artifact/com.icecreamqaq.kvue/kvui/0.0.1) for typed HTML elements.\
`kvue.version.get()` keeps it on the same version as the plugin.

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

Now [write and mount your first component](./components.md).\
If your app already uses a different Kotlin version, check the [compatibility table](../ide-and-build.md#kotlin-compatibility) before changing it.
