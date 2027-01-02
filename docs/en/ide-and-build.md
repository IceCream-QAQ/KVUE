# IDE and build integration

## IDE support for both stacks

Both KVUE `0.0.3` setups share the runtime, KVUI, KSP processor and compiler plugin. Choose the editor plugin based on how the module is imported.

| Project | Build | IntelliJ IDEA |
| --- | --- | --- |
| [KMP with Gradle](./guide/start.md#add-kvue-to-an-existing-project) | Gradle resolves Maven artifacts. The example uses Kotlin 2.5.0 and KSP 2.3.12. | Install KVUE and sync Gradle for K2 editor declarations. |
| [KJS with Vite](./guide/kjs.md) | `@evil-kt/kjs@0.0.7` loads the processor and plugins from `@icecreamqaq/kvue` with Kotlin 2.5.0 and KSP 2.3.15. | Install the kjs plugin matching the CLI. The npm package supplies KVUE declarations through `plugins/editor.mjs`. |

Both plugins can stay enabled. When a module has both a generated `.kjs-idea` source root and a library whose name starts with `kjs /`, KVUE leaves declarations, diagnostics and navigation to kjs. A `kotlin.json` file alone has no effect on KMP analysis.

For missing declarations in KJS, run `npx kjs env --explain` in the app directory to check the browser environment and `npx kjs deps --explain` to check that KVUE loads. The Gradle settings, compatibility matrix and generated source options below apply to KMP.

## Module responsibilities

| Module | Responsibility |
| --- | --- |
| `kvue-runtime` | Annotations, Vue bindings and the runtime API used by generated code |
| `kvui` | HTML element functions, DOM attributes, typed events and form bindings |
| `kvue-diagnostics-core` | Shared rules for component declarations, names, bindings, value constraints and slots |
| `kvue-codegen-core` | KotlinPoet models, Kotlin implementations and declarations for the editor |
| `kvue-ksp` | KSP symbols, aliases and generic inheritance, source locations and generated Kotlin files |
| `kvue-compiler-plugin` and its two variants | Kotlin IR checks and transformations for bindings and slots |
| `tools/js-components` (`:js-component-importer`) | Static JS/TS analysis, Node.js tests, browser integration tests and fixtures |
| `kvue-gradle-plugin` | Dependency and task configuration, source directories and the bundled importer |
| `kvue-idea` | Background analysis, K2 virtual declarations, updates, source navigation and hiding stale generated declarations |
| `kjs/` | npm packaging and adapters for Vue single-file components, npm components, rendering and the editor |
| Root project | Plugin versions, module registration and aggregate checks |
| `examples/element-plus-demo` | Standalone application that consumes Maven artifacts and builds a production bundle |

`ComponentModel` is independent of KSP symbols, PSI, `KaType` and Gradle projects.\
Each adapter manages its own source locations and symbol lifetimes.\
KSP and IDEA both call `ComponentCodegen`.\
IDEA requests typed declarations with placeholder bodies. KSP writes executable Kotlin.

KSP checks component declarations, constructors, props, events, exposed members and slots.\
The Kotlin compiler handles other properties and helpers, so a valid Kotlin/JS `dynamic` implementation detail need not delay generation.

Runtime browser tests cover component behavior and slots.\
KVUI tests cover forms and DOM elements.\
The importer tests third-party components.\
Each suite configures its own test processor and compiler plugin.\
Test processors stay out of main dependencies.\
Webpack test settings live in `gradle/webpack`.

```mermaid
flowchart LR
    R[runtime]
    U[kvui / HTML elements] --> R
    K[KSP adapter] --> C[codegen-core]
    I[IDE plugin] --> C
    C --> D[diagnostics-core]
    K --> D
    P[IR compiler plugin] --> D
    B[Playground] --> D
    K --> F[Kotlin implementation]
    I --> V[Virtual K2 declarations]
    F --> R
    G[Gradle plugin] -. configure dependencies and tasks .-> K
    G -. add runtime .-> R
    G -. generate .-> J[TS/JS importer]
    I -. analyze .-> J
    N[KVUE npm package] --> K
    N --> P
    N --> U
    N --> E[kjs editor adapter]
```

## Shared diagnostics

`kvue-diagnostics-core` holds common Kotlin Multiplatform rules in `commonMain`.\
KSP, the compiler and IDEA use its JVM artifact.\
The browser uses the Kotlin/JS artifact.

| Check | When it runs |
| --- | --- |
| `ComponentDiagnostics` | Before KSP generates code and when IDEA analyzes declarations, constructors, props, events, slot structure and names |
| `CallDiagnostics` | During editing and before compiler rewrites, for optional defaults, conflicting arguments, binding targets, JavaScript value constraints, slot placement and local captures |

For a `vModel` binding to a read-only variable, K2 and IR each resolve the variable and setter visibility.\
The same rule then determines the diagnostic.\
KSP checks component declarations separately.

Gradle resolves the diagnostics library for KSP and IR automatically. You can leave it out of `jsMain`.\
During sync, IDEA reads generator and diagnostics versions from the processor dependency graph.\
Upgrade KVUE modules together.\
If you override a version, check both processor and compiler classpaths.

The [Playground (in Chinese)](../playground.md) can identify simple read-only bindings, argument conflicts, some invalid literals, defaults and slot errors in the original code.\
Browser analysis has limited information about inheritance, generics and cross-file setters.\
Run the project build for full checking.

When invoking the Kotlin compiler directly, pass the compiler plugin and matching JVM diagnostics JAR.\
For Kotlin 2.5.0, use `-Xplugin=/path/to/kvue-compiler-plugin-<version>.jar -Xplugin=/path/to/kvue-diagnostics-core-jvm-<version>.jar`.\
Older releases that bundle diagnostics in a single JAR keep their original invocation.

## Kotlin compatibility

New applications default to Kotlin 2.5.0.\
Keep your existing version if it appears in the table.\
The Gradle plugin reads the Kotlin compiler version and selects one of three KVUE artifacts, all published with the same KVUE version.

| Application Kotlin version | Compiler plugin artifact | Gradle in consumer tests |
| --- | --- | --- |
| 2.3.21 | `kvue-compiler-plugin-kotlin-2.3.21` | 9.2.1 |
| 2.4.0, 2.4.10 | `kvue-compiler-plugin-kotlin-2.4.0` | 9.2.1 |
| 2.4.20, 2.4.21, 2.5.0 | `kvue-compiler-plugin` | 9.7.1 |

An unrecognized compiler version stops configuration with the supported choices.\
Runtime and KVUI KLIBs are built with Kotlin 2.3.21.\
The application's compiler version determines the JS standard library and DOM library.\
Tests use KSP 2.3.12.\
IDEA compatibility is independent of the application's Kotlin version.

The [variant build script](https://github.com/IceCream-QAQ/KVUE/blob/master/kvue-compiler-plugin/variant.gradle) isolates compile and test classpaths.\
Kotlin 2.3.21 and 2.4.0 use different extension registration interfaces.\
The IR diagnostics API changed again in 2.4.20.\
Earlier variants include file and line information in messages.\
Later variants use structured locations.

To add support for another compiler, check [Kotlin's Gradle compatibility ranges](https://kotlinlang.org/docs/gradle-configure-project.html), then update the [artifact selection rules](https://github.com/IceCream-QAQ/KVUE/blob/master/kvue-gradle-plugin/src/main/kotlin/com/IceCreamQAQ/KVUE/gradle/KvueCompilerSubplugin.kt), consumer tests and CI matrix.\
Exercise production code and invalid programs to detect binary incompatibilities in diagnostic reporting.

## Gradle plugin

KVUE `0.0.3` is available on Maven Central.\
Apply Kotlin Multiplatform and the official KSP plugin explicitly alongside `com.icecreamqaq.kvue`.\
Configure [Maven Central for both plugins and project dependencies](./guide/start.md#add-kvue-to-an-existing-project).

```kotlin
plugins {
    kotlin("multiplatform") version "2.5.0"
    id("com.google.devtools.ksp") version "2.3.12"
    id("com.icecreamqaq.kvue") version "0.0.3"
}

kotlin { js { browser(); binaries.executable() } }

kvue {
    // The runtime, processor and compiler plugin default to the plugin version.
    // Choose an existing Kotlin/JS target. The default is js.
    targetName.set("js")
    // Optional. Set this only for imports. KVUE detects kvue.components.json automatically.
    // componentsFile.set(layout.projectDirectory.file("kvue.components.json"))
}
```

For the selected Kotlin/JS target, the plugin performs the following steps.

1. Add `com.icecreamqaq.kvue:kvue-runtime` to the main source set's `api` configuration.
2. Add `kvue-ksp` to `kspJs` and `kspJsTest`.\
   Set `processTests.set(false)` to skip test processing.
3. When there is an import configuration, register `generateKvueJsComponents` or `generateKvueJsTestComponents` and add TypeScript as a development dependency.
4. Connect generated declarations to source sets or only to KSP and Kotlin compile tasks according to `exposeGeneratedSources`.
5. Order npm installation, import generation, KSP, source preparation and compilation.\
   The official KSP plugin creates and runs KSP tasks.
6. Register configuration files, package metadata, discovered files and outputs for up-to-date checks.\
   Reports contain absolute paths, so the importer does not use a cross-directory build cache.

```text
npm install → generateKvueJsComponents → KSP → Kotlin/JS compilation → bundle
App @VueComponent declarations ──────↗
```

Use `addRuntimeDependency` or `addProcessorDependency` to manage either dependency yourself.\
This repository uses `runtimeProject`, `processorProject` and `compilerProject` for project dependencies.\
Applications normally use Maven coordinates.

The compiler plugin is enabled by default.\
Only set `compilerPluginEnabled.set(false)` for builds that can omit its transformations.\
`testComponentsFile` configures imports for tests separately.\
Each module currently selects one JS target.

To test local changes in another project, run these commands from your KVUE checkout.\
Skip this step for the release on Maven Central.

```bash
./gradlew publishToMavenLocal
./gradlew -p kvue-gradle-plugin publishToMavenLocal
```

For local testing only, put `mavenLocal()` before `mavenCentral()` in both repository lists.

The plugin includes the JS importer.\
To use HTML elements, add `implementation("com.icecreamqaq.kvue:kvui:0.0.3")` to `jsMain`.\
The precompiled KVUI functions use the same `@VBind` contract as generated components.

## How bindings compile

The generator pairs a prop with its update event.\
`modelValue` and `onUpdateModelValue` generate `bindModelValue` and `vModel`.\
`visible` and `onUpdateVisible` generate `bindVisible`.\
This also works with `@Emit(name = "update:visible")` and imported Vue components.

```kotlin
private var text by ref("")
private var opened by ref(false)

override val body = RenderFun {
    ElInput(vModel = text)
    ElDialog(bindModelValue = opened)
    // For a visible / update:visible pair, use Popup(bindVisible = opened)
}
```

Pass the writable property itself.\
During IR transformation, the compiler expands the input binding to the equivalent of the following call.

```kotlin
ElInput(modelValue = provided(text), onUpdateModelValue = { text = it })
```

Argument evaluation order is preserved.\
With `vModel = obtainState().text`, the receiver is evaluated once per call.\
The callback writes to that same object.\
Assignments to local, member, top-level and delegated variables use the real Kotlin setter without runtime reflection.\
Use `ref` or another reactive declaration if a write should trigger rendering.

The compiler checks writability, setter visibility, type compatibility, conflicting aliases, duplicate prop or update arguments and required controlled props.\
Unpaired required props use normal Kotlin argument checks.\
A generated binding name that collides with an existing parameter is a generation error.

An update event needs at least one value. The first argument supplies the new value.\
The compiler checks assignments after substituting generic arguments.\
A vararg event's first value is checked as `Any?`.\
Native KVUI forms use a separate `nativeDom` marker because Vue's DOM directive determines the value.

For `vModel` and `bindModelValue` targeting a non-nullable `Boolean`, the compiler uses `bindingBooleanValue` to convert broad update values according to JavaScript truthiness.\
Other component bindings still reject `Any` and `Any?` events for narrower targets.\
See [Boolean write-back](./guide/binding.md#boolean-write-back).

```kotlin
// var enabled by ref(true)
ElSwitch(vModel = enabled)
// After expansion
ElSwitch(modelValue = enabled, onUpdateModelValue = { enabled = bindingBooleanValue(it) })
```

Constants, `val`, function results, property references, indexed expressions and safe calls cannot serve as binding targets.\
Wrap custom access in a `var` with a getter and setter.

Generated APIs retain `@VBind`, `@RequiredBindingProp` and `@JsDomain` in their binaries so the compiler can process calls across modules.\
Without the plugin, binding entry points fail at runtime and ordinary arguments lose union and literal checks.\
IDEA reads the same annotations through K2 and uses the same rules for virtual and generated declarations.

String constraints follow local `val` initializers, aliases and every branch of `if` or `when`.\
For a `variant` that accepts only `"primary"` and `"secondary"`, use `val mode = if (active) "primary" else "secondary"` and pass `variant = provided(mode)`.\
When a variable, delegated property, `String` parameter or return value has no provable set of values, map it to legal literals with `when`.

## Generated source visibility

```kotlin
kvue {
    exposeGeneratedSources.set(false)
}
```

With `true`, generated files appear in source sets and the IDE model.\
With `false`, KVUE still generates and compiles its interfaces and DSL implementations but keeps them out of IDE source roots.\
This setting applies to main and any processed test compilation.

The first setting present in the following list wins.

1. `-Pkvue.exposeGeneratedSources=true` or `false`, also accepted in `gradle.properties`.
2. An explicit `kvue.exposeGeneratedSources.set(...)` in the build script.
3. The user environment variable `KVUE_EXPOSE_GENERATED_SOURCES`.
4. The IDEA plugin's operation-specific `KVUE_EXPOSE_GENERATED_SOURCES_DEFAULT=false`.
5. The built-in default, `true`.

Values accept only `true` or `false`, ignoring case and surrounding whitespace.\
Gradle providers track environment changes and invalidate the affected configuration cache.\
One daemon can run both modes.

Without the IDEA plugin, build once for generated completions.\
With the plugin, IDEA sync and build operations normally hide KVUE sources and K2 provides virtual declarations.\
External terminals use their own environment.\
For a one-off check, run the following command.

```bash
./gradlew -Pkvue.exposeGeneratedSources=false check
```

Sync Gradle after changing visibility or enabling or disabling the IDEA plugin.\
A terminal build does not refresh the imported IDE model.\
K2 can shadow generated files to avoid duplicate declarations even with an old model or explicitly visible sources.

### Isolate KSP output

Several processors can share a KSP output directory.\
The Gradle plugin asks KVUE to place its own files under `__kvue__/`.\
Without the plugin, the processor follows KSP's standard layout.

When exposure is disabled, `prepareKvueJsMainSources` and `prepareKvueJsTestSources` use Gradle `Sync` after KSP.

- `build/generated/kvue/build-only/<target>/<compilation>/kvue` feeds the Kotlin compile task.
- The sibling `other` directory supplies other processors' files to the source set and IDE.
- The original `build/generated/ksp/.../kotlin` remains under KSP's control, including incremental state.\
  It leaves the IDE source roots for that compilation.
- External interfaces feed KSP and Kotlin compile inputs directly.

Directory ownership keeps other processors' `*KVueGenerated.kt` files visible.\
Running KSP directly also triggers preparation. Sync removes stale outputs.\
The prepared directories stay outside KSP inputs to prevent cycles.

Tests cover both `kotlin` and the experimental `generatedKotlin` registration paths with Kotlin 2.4.21 and KSP 2.3.12.\
Rerun the plugin integration tests after upgrading either tool.

## IDEA compatibility

One K2 plugin ZIP targets IntelliJ IDEA **2026.1 through 2026.3**, builds `261.22158.277` through `263.*`.\
To build the plugin, run Gradle with JDK 25 and compile against the initial 2026.1 SDK using a JDK 21 toolchain.\
Regular applications use JDK 21.

```bash
# Run from the repository root with JAVA_HOME set to JDK 25.
./gradlew -p kvue-idea test buildPlugin verifyIdeaCompatibility
```

Gradle downloads the IDEs by default.\
To use local installations, pass a property such as `-PideaHome263=...`.\
On macOS, point to the app's `Contents` directory.\
Keep `ideaHome` on the first supported SDK so the plugin cannot accidentally reference newer APIs.

| Task | IDEA | Local installation property |
| --- | --- | --- |
| `test` | 2026.1 | `ideaHome` |
| `testIdea261Patch` | 2026.1.5.2 | `ideaHome261Patch` |
| `testIdea262` | 2026.2.3 | `ideaHome262` |
| `testIdea263` | 2026.3 | `ideaHome263` |

`verifyIdeaCompatibility` runs these tests and verifies plugin structure and binary compatibility.\
Each environment checks the running build number.\
Real KLIB tests default to the Kotlin/JS 2.5.0 standard and DOM libraries.\
Pass `-Pkvue.idea.jsVersion=2.3.21` to retest the minimum.\
Check [JetBrains build ranges](https://plugins.jetbrains.com/docs/intellij/build-number-ranges.html) before changing the supported range.

Install `kvue-idea/build/distributions/kvue-idea-<version>.zip` with **Install Plugin from Disk**.\
Sync Gradle once to discover runtime libraries and source sets.\
You can then edit components without running generation first.

In a development sandbox, `runIde` sets `kvue.development.refreshGradleOnStartup=true`.\
Once the project is trusted and the external project manager is ready, it refreshes the Gradle model and local KLIB and source paths.\
A normal ZIP installation uses regular Gradle sync.

The optional Gradle integration sets the default visibility variable for sync and task execution through `GradleExecutionHelperExtension.configureSettings`.\
It changes only the current operation's settings copy.\
It preserves explicit variables, `PATH`, `JAVA_HOME`, environment inheritance and saved run configurations.

### Inspect the active generator and diagnostics

In a trusted project, sync after changing the KVUE version, then open **Tools → KVUE → Show Analysis Status**.\
Each recognized compilation shows the Gradle plugin, generator, diagnostics source and IR status.

IDEA inspects each subproject with the KVUE plugin.\
For the main JS target and KSP-enabled tests it reads the `kvue-codegen-core` version selected by `kvue-ksp`.\
Substitution can change that version independently.\
The generator produces declarations for Kotlin and imported components.\
K2 resolves symbols, types, visibility and source locations.\
The diagnostics module selects messages and severity.

| Status | Meaning |
| --- | --- |
| `0.0.1 adapter` | An early build lacks the generator interface. The Maven Central release of `0.0.1` includes it. Check repository order if you see this status. |
| `bundled generator` | The IDE uses the bundled generator. Check the sync result, source roots, JAR and protocol version. |
| `project diagnostics v1` | The project's rules are active. `v1` identifies the interface. See `kvue-diagnostics-core` for the artifact version. |
| `bundled diagnostics` | The IDE supplies the rules when the project lacks a compatible diagnostics interface. Maven Central’s `0.0.1` includes that interface. |
| `IR off` | Binding, JavaScript value, slot and optional prop checks tied to IR are disabled. Declaration checks remain active. |

For example, an optional prop without a default gets a diagnostic on `property<String>()`.\
An invalid `@Emit` can prevent generation for that component while other components retain navigation and completion.\
Analysis status explains failures and fallbacks.\
Updating project dependencies and syncing picks up rule changes.\
A rule that needs new K2 information may require an IDEA plugin update.

Project generators and diagnostics run in IDEA's process.\
Class loaders isolate types across versions but do not restrict system access.\
Trust only projects and dependencies you know.\
Untrusted projects cannot load these modules or run the Node.js importer.

### How editor declarations update

The plugin uses `KaResolveExtensionProvider` and `KaResolveExtensionFile`.\
Kotlin analysis and project generator calls happen outside the callbacks.

1. A background smart read action scans PSI.\
   K2 resolves annotations, delegate types, type aliases and substituted inherited types.
2. The plugin converts types into an independent model.\
   After the read action, it generates declarations and stores a snapshot of declarations and navigation data without retaining project loaders, `KaSymbol` or `KaType`.
3. Resolve Extension callbacks read that snapshot for resolution, completion and automatic imports.
4. Committed PSI changes trigger a combined refresh.\
   Module and out-of-block invalidation events refresh scopes, parameter info and resolution.
5. `getShadowedScope()` hides only the files represented by virtual declarations.\
   Disk files remain available for normal builds.

See the [Resolve Extension interface](https://github.com/JetBrains/kotlin/blob/master/analysis/analysis-api/src/org/jetbrains/kotlin/analysis/api/resolve/extensions/KaResolveExtension.kt) and [provider constraints](https://github.com/JetBrains/kotlin/blob/master/analysis/analysis-api/src/org/jetbrains/kotlin/analysis/api/resolve/extensions/KaResolveExtensionProvider.kt).

### Configure third-party analysis

IDEA prefers explicit mappings in `kvue.ide.json`, then mappings from Gradle sync.\
Otherwise it looks for `kvue.components.json` in the project root and associates it with `src/main/kotlin` or `src/jsMain/kotlin`.

Install npm dependencies first.\
Analysis uses `node` on the system path and the local `build/js/node_modules` or `node_modules` directory.\
It never starts Gradle, KSP or package installation itself.

For custom directories or multiple source sets, put this editor configuration in `kvue.ide.json` at the project root.

```json
{
  "nodeExecutable": "node",
  "nodeModules": "build/js/node_modules",
  "imports": [
    { "configuration": "kvue.components.json", "sourceRoots": ["src/main/kotlin"] },
    { "configuration": "tools/js-components/fixtures/components.json", "sourceRoots": ["tools/js-components/src/jsTest/kotlin"] }
  ]
}
```

Use project-relative paths.\
Each `sourceRoots` group should identify one imported Kotlin source module and include at least one Kotlin file.\
Omitted settings use defaults.\
Changes to declarations, configuration or project roots trigger background analysis.\
Ordinary Kotlin edits reuse cached external data.\
Separate refresh queues keep Kotlin declarations available if Node.js is missing or external analysis fails.

### Go to declaration

Use **Go to Declaration** on a generated function, definition or interface.

- Kotlin components navigate to their classes.\
  Parameters navigate to the corresponding `@Prop` or `@Emit`.
- Third-party symbols navigate to the original `.d.ts` declaration through aliases, defaults and re-exports.
- Source analysis navigates to a definition or export in JS, MJS or CJS.
- If a location is stale, IDEA falls back to the source file, JavaScript entry or import configuration.\
  It opens the file without selecting an incorrect token.

Reports record UTF-16 positions and declaration text to handle line endings.\
Smart range pointers follow unsaved edits.\
`GotoDeclarationHandler` handles only known KVUE virtual files.\
Navigation uses cached results without launching Node.js or nested Kotlin analysis.\
It needs neither generated KSP files nor a JavaScript PSI plugin.

Restart the development IDE after plugin updates.\
If a library has changed, choose **Tools → KVUE → Refresh Component Declarations**.\
To inspect the model and schema as JSON on standard output without writing Kotlin sources, run the following command.

```bash
node tools/js-components/generate.cjs --analyze --config tools/js-components/fixtures/components.json --node-modules build/js/node_modules
```

## Tests and scope

Run `node kjs/dual.mjs` to compare six KVUE artifacts, KSP output, component behavior and error reporting in [independent KMP and KJS projects](./guide/start.md#compare-the-two-projects).

| Command from the checkout | Coverage |
| --- | --- |
| `./gradlew check` | Libraries, generator, three compiler variants, importer and diagnostics |
| `./gradlew :kvue-runtime:jsBrowserTest` | Instances, props, events, slot execution and nullable bindings |
| `./gradlew :kvui:check` | DOM, forms and generated tag consistency |
| `./gradlew :js-component-importer:check` | Static JS/TS analysis, external components and real Element Plus bindings |
| `./gradlew -p examples/element-plus-demo -PkvueVersion=0.0.3 jsBrowserDistribution` | Production build of the demo using KVUE 0.0.3. Gradle checks the local demo repository first, then Maven Central. |
| `./gradlew -p kvue-gradle-plugin test validatePlugins` | Separate consumer builds, dependency and task ordering, visibility, KSP outputs and configuration cache reuse |
| `./gradlew -p kvue-idea test buildPlugin verifyIdeaCompatibility` | Four IDE environments, K2 diagnostics, navigation, completion, unsaved edits, real KLIBs, project wizard and Gradle settings |

In local IU 262.10968.63 tests, the test launcher isolates an unrelated obfuscated startup extension that resolves as an interface.\
The analysis and editor APIs use the actual SDK.\
The distribution ZIP excludes that test adjustment.

The plugin uses experimental K2 interfaces. Other IDEA versions and Android Studio remain untested.\
The current index scans the project as a whole.\
See [JS and TS import limits](./vue-js-components.md#limits-of-source-analysis) for complex third-party types.\
Editor declarations stay outside Gradle source sets.\
KSP still validates the build even when no IDE plugin is installed.
