# Create a KVUE project in IntelliJ IDEA

The KVUE wizard creates a Kotlin Multiplatform (KMP) project with a JS target. For npm projects, follow the [KJS and Vite guide](./guide/kjs.md) and open the app directory with the kjs IDEA plugin.

Use IntelliJ IDEA 2026.1 through 2026.3 with Kotlin K2 and the bundled Gradle plugin enabled.\
[Install the KVUE plugin](./guide/start.md#create-an-app-in-intellij-idea).\
Choose **New Project** on the welcome screen or **File → New → Project**, then select **KVUE** on the left.

## Choose project settings

| Option | What to choose |
| --- | --- |
| Name and location | Set the project name and directory. Optionally initialize Git. |
| Package | The Kotlin package for the starter files. The default is `app`. |
| Template | Choose **基础界面（KVUI）** for HTML elements or **Element Plus** for imported Vue components. |
| JDK | Select JDK 21 or newer. You can add a JDK through IDEA's SDK chooser. |
| KVUE version | Defaults to the IDEA plugin version. The runtime, KVUI, KSP processor and compiler plugin use the same release. |
| Repository (**依赖仓库**) | Choose **Maven Central** for release `0.0.3`. Snapshot builds default to GitHub Packages. |

Both templates have an editable name, a counter and a reset button.\
The Element Plus template also sets up `ElInput`, `ElButton`, `ElCard`, the npm dependency, CSS imports and component analysis.

The plugin includes the templates and Gradle wrapper.\
Creating files needs no template download and preserves existing files.\
The first Gradle sync and build download dependencies.

## Choose a repository

### Maven Central

Select **Maven Central** for KVUE `0.0.3`.\
The wizard adds `mavenCentral()` to the plugin and dependency repository lists.\
No GitHub token or local build is needed.

If you installed a snapshot of the IDEA plugin, set **KVUE 版本** to `0.0.3` and **依赖仓库** to **Maven Central** to use the release.

### Local Maven repository

To test changes to KVUE itself, first [build the local artifacts](https://github.com/IceCream-QAQ/KVUE/blob/master/kvue-gradle-plugin/README.md#local-build).\
In the project wizard, select `.gradle/kvue-demo-repository` under the root of your KVUE checkout.

The wizard uses a file repository without GitHub credentials.\
Gradle still downloads other dependencies from Maven Central, the Gradle Plugin Portal and npm.

### GitHub Packages

For a development snapshot such as `0.0.3-SNAPSHOT`, choose **GitHub Packages** and set the matching version.\
Set these properties in your **user-level** `~/.gradle/gradle.properties` before syncing.

```properties
kvue.github.user=YOUR_GITHUB_USERNAME
kvue.github.token=YOUR_CLASSIC_PAT_WITH_READ_PACKAGES
```

Alternatively, set `GITHUB_ACTOR` and `GITHUB_TOKEN` before starting IDEA.\
Explicit Gradle properties take precedence.\
Use a classic personal access token with `read:packages`.\
Keep the token out of project files. The wizard neither creates nor stores it.

## Run the application

Choose **Create**. The wizard generates the Kotlin/JS project, wrapper, component, HTML and CSS.\
IDEA selects your JDK, links the Gradle project and starts syncing.\
It opens `App.kt` and adds two run configurations.\
Open `Main.kt` to see where Vue mounts the app.

| Run configuration | Terminal equivalent |
| --- | --- |
| **KVUE 开发服务器** (development server) | `./gradlew jsBrowserDevelopmentRun --continuous` |
| **KVUE 生产打包** (production bundle) | `./gradlew jsBrowserDistribution` |

On Windows, use `.\gradlew.bat`.\
Open [localhost:5173](http://127.0.0.1:5173) after the development server starts. Edit and save `App.kt` to rebuild.\
Production files go to `build/dist/js/productionExecutable`.

For Element Plus analysis, make `node` available on IDEA's `PATH` and run the Gradle build once to install npm dependencies.\
Gradle manages its own Node.js for command-line builds.\
If declarations still appear unresolved, choose **Tools → KVUE → Refresh Component Declarations**.

The wizard keeps the [generated source visibility defaults](./ide-and-build.md#generated-source-visibility).\
The KVUE IDEA plugin supplies virtual declarations during editing.\
Without it, build once to generate regular Kotlin sources.
