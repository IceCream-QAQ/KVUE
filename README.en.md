<p align="center">
  <img src="kvue-idea/src/main/resources/META-INF/pluginIcon.svg" width="100" height="100" alt="KVUE">
</p>

<h1 align="center">KVUE</h1>

<p align="center"><a href="README.md" lang="zh-CN">简体中文</a> · English</p>

<p align="center"><strong>Write type-safe Vue 3 components in Kotlin/JS</strong></p>

<p align="center">
  <a href="https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml"><img src="https://github.com/IceCream-QAQ/KVUE/actions/workflows/ci.yml/badge.svg?branch=master" alt="Build status on master"></a>
  <a href="docs/en/ide-and-build.md#kotlin-compatibility"><img src="https://img.shields.io/badge/Kotlin-JS-7F52FF?logo=kotlin&amp;logoColor=white" alt="Kotlin/JS"></a>
  <a href="docs/en/api/runtime.md"><img src="https://img.shields.io/badge/Vue-3-42B883?logo=vuedotjs&amp;logoColor=white" alt="Vue 3"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-56718D" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <a href="#run-the-demo">Run the demo</a> ·
  <a href="kvue-gradle-plugin/README.md">Gradle plugin</a> ·
  <a href="docs/en/guide/start.md">Getting started</a> ·
  <a href="docs/en/api/index.md">API reference</a> ·
  <a href="#build-the-docs">Documentation site</a>
</p>

KVUE lets you use HTML elements, your own Kotlin components and third-party Vue components in the same `RenderFun`. Kotlin checks calls and bindings at compile time. Vue tracks dependencies, updates the DOM and manages component lifecycles.

## Write a component

```kotlin
@VueComponent
class Greeting : Component() {
    private var name by ref("Kotlin")

    override val body = RenderFun {
        input(vModel = name, placeholder = "Your name")
        span { text("Hello, $name!") }
    }
}
```

Typing in the input writes to `name`. The greeting updates because the render function reads that same reactive property. Change `var` to `val` and the compiler will flag the binding because it can no longer write to its target.

Kotlin Symbol Processing (KSP) generates `GreetingVue`. To mount it, call `createApp(GreetingVue.definition).mount("#app")` from `main()`.

[Complete project setup](kvue-gradle-plugin/README.md#add-the-plugin-to-a-project) · [Mount a component](docs/en/guide/components.md#mount-the-app) · [Element Plus example](docs/examples/src/jsMain/kotlin/ElementDemo.kt)

## Run the demo

Set `JAVA_HOME` to a **JDK 21** installation. The following commands build KVUE from source into `.gradle/kvue-demo-repository` inside the checkout, then start the Element Plus app. No GitHub token is needed.

```bash
git clone https://github.com/IceCream-QAQ/KVUE.git
cd KVUE
./gradlew --init-script tools/publish-demo.gradle \
  -Pkvue.exposeGeneratedSources=true \
  publishAllPublicationsToKvueDemoRepository \
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
./gradlew -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

<details>
<summary>Windows PowerShell</summary>

```powershell
git clone https://github.com/IceCream-QAQ/KVUE.git
Set-Location KVUE
.\gradlew.bat --init-script tools/publish-demo.gradle `
  '-Pkvue.exposeGeneratedSources=true' `
  publishAllPublicationsToKvueDemoRepository `
  :kvue-gradle-plugin:publishAllPublicationsToKvueDemoRepository
.\gradlew.bat -p examples/element-plus-demo jsBrowserDevelopmentRun --continuous
```

</details>

Open [localhost:5173](http://127.0.0.1:5173). Toggle the switch, focus the input or change a label in [the demo source](examples/element-plus-demo/src/jsMain/kotlin/demo/Playground.kt) and save it.

## Use KVUE in your own project

Get [`0.0.1`](gradle/kvue.version) from **GitHub Packages** or build it locally as shown above. See the [Gradle plugin guide](kvue-gradle-plugin/README.md) for the repositories, plugins and dependencies, or [create a project in IntelliJ IDEA](docs/en/new-project.md). The plugin ID and Maven group use lowercase `com.icecreamqaq.kvue`. Kotlin imports use `com.IceCreamQAQ.KVUE`.

| Topic | What you can do |
| --- | --- |
| [Props and events](docs/en/guide/props.md) | Declare inputs, callbacks and public methods with `@Prop`, `@Emit` and `@Expose`. |
| [State and forms](docs/en/guide/binding.md) | Store state in `ref`, derive values with `computed` and bind inputs with `vModel`. |
| [Slots](docs/en/slots.md) | Supply named content and read typed parameters in scoped slots. |
| [Vue libraries](docs/en/vue-js-components.md) | Import components from TypeScript declarations or JavaScript source and use [Vue directives and built-ins](docs/en/directives-and-builtins.md). |
| [Tooling](docs/en/ide-and-build.md) | Check Kotlin compatibility and see how the IDE, KSP and the compiler share diagnostics. |

## Build the docs

With JDK 21, Node.js and Bun installed, run these commands from the repository root.

```bash
cd docs
bun install --frozen-lockfile
bun run dev
```

Open the URL printed by VitePress. The default language is Simplified Chinese. Choose **English** or open `/en/`. The **Playground** stays in Chinese. You can edit Kotlin in the browser, preview changes with JavaScript or load the optional K2 compiler on demand.

[![The Chinese Playground showing Kotlin code alongside a live Element Plus form](.github/assets/playground.png)](docs/playground.md)

`bun run build:site` builds the site with JavaScript preview. `bun run build` also produces a separate browser compiler archive. See the [deployment notes in Chinese](CONTRIBUTING.md#分开部署文档站和编译器).

## Contributing and licensing

[Report an issue](https://github.com/IceCream-QAQ/KVUE/issues) or open a pull request. A small component that reproduces a problem is especially useful. The [contribution guide in Chinese](CONTRIBUTING.md) lists the modules and test commands.

KVUE source code, examples and Playground code use the [Apache License 2.0](LICENSE). Original documentation prose and diagrams use [CC BY 4.0](docs/en/LICENSE.md). The project icon adapts Evan You's Vue.js logo under the [Vue artwork terms](https://github.com/vuejs/art/blob/master/README.md) and [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). See [third-party notices](THIRD-PARTY-NOTICES.md) for other materials.
