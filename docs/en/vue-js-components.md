# Import third-party Vue components

These examples use Vue 3.5.44. Choose the import path for your build.

- **KMP with Gradle** uses [`kvue.components.json`](#add-an-npm-package) and KSP to generate Kotlin interfaces. The KVUE IDEA plugin provides editor declarations.
- **KJS with Vite** supports [direct npm imports and local `.vue` files](./guide/kjs.md#import-vue-components). kjs reads types and Vite compiles the template. Pass optional props directly or omit them to keep the Vue defaults. The Gradle tasks and `provided(...)` examples below apply to KSP interfaces.

## How Vue recognizes a component

Vue inspects the `type` passed to `createVNode(type, props, children)`.

| Value | How Vue handles it |
| --- | --- |
| A string such as `"div"` | A native element |
| A non-null object | A stateful component definition |
| A function | A functional component |

Built-ins and compatibility cases have dedicated paths.\
Ordinary component objects need no base class or hidden marker.\
`__v_isVNode` identifies a VNode that already exists.\
Vue compares the `type` reference and `key` during updates, so reuse definitions and create fresh VNodes on each render.\
See [Vue's VNode implementation](https://github.com/vuejs/core/blob/v3.5.44/packages/runtime-core/src/vnode.ts).

`defineComponent(optionsObject)` returns the object at runtime and helps TypeScript infer types.\
`defineComponent(setupFunction)` wraps the function in an object as `setup`.\
Wrapping an imported functional component this way changes how Vue calls it.\
See [defineComponent](https://github.com/vuejs/core/blob/v3.5.44/packages/runtime-core/src/apiDefineComponent.ts).

Vue initializes props and slots, calls `setup` and looks for a render function.\
It may come from `setup`, a `render` option or a `template` when runtime compilation is available.\
Even an empty object gets as far as component initialization before Vue warns about a missing render function or template.\
See [component initialization](https://github.com/vuejs/core/blob/v3.5.44/packages/runtime-core/src/component.ts).

A `typeof` check alone cannot distinguish components from module namespaces, plugin objects with `install()` or utility functions.

## How KVUE imports components

```mermaid
flowchart LR
    D[Library .d.ts] --> T[TypeScript type checker]
    J[JS / TS source and JSDoc] --> A[Static AST analysis]
    J --> T
    A --> S[JsComponent interfaces]
    T --> S[JsComponent interfaces]
    S --> K[KSP]
    K --> F[RenderGroup extensions]
    R[Original JS export] --> V[createVNode]
    F --> V
```

`tools/js-components/generate.cjs` uses the TypeScript Compiler API to analyze declarations, JavaScript and TypeScript.\
`source-analysis.cjs` reads Vue-specific source structures.\
The analysis never invokes the library entry point, factories or getters.\
The application imports the original component at runtime.

The importer uses the JavaScript API from TypeScript 6.0.3.\
TypeScript 7 changed this API, so upgrading the tool dependency requires adapting the importer.\
See the [TypeScript Compiler API guide](https://github.com/microsoft/TypeScript/wiki/Using-the-Compiler-API).

Automatic discovery recognizes three shapes.

- A Vue constructor type exposes `$props` and `$emit` on its public instance.\
  A `new()` signature on `DefineComponent` describes the instance to the type checker.\
  KVUE never constructs the export with `new`.
- A callable type such as `FunctionalComponent` describes props and events.
- An options object provides a render function, a template or a `setup` that returns a render function.\
  KVUE reads its props and emits.

For exports that automatic discovery cannot classify, select them explicitly in the import file.\
Missing or unsupported exports produce an error.

## What the importer can infer

With [allowJs](https://www.typescriptlang.org/tsconfig/allowJs.html), one TypeScript program can read `.js`, `.mjs`, `.cjs` and TypeScript files.\
The checker follows imports, aliases, exports and [JSDoc types](https://www.typescriptlang.org/docs/handbook/type-checking-javascript-files.html).\
The syntax tree preserves literal information the checker might widen.

| Input | How KVUE reads it |
| --- | --- |
| Public props, overloaded events and complex types in `.d.ts` | Type checker |
| JavaScript function types and JSDoc parameters | Type checker |
| `props: ['title']`, `emits: ['change']` | Literal strings in the syntax tree, even if the inferred type is `string[]` |
| `required: true` | Literal boolean, even when imported from a constant with a wider type |
| `defineComponent({...})`, aliases, constants and spreads | Static traversal of the syntax tree |

KVUE recognizes aliased, namespaced and CommonJS uses of `defineComponent`, including its setup-function overload.\
It also reads direct options objects and top-level `Component.props` and `Component.emits` on functional components.\
Props support arrays, object declarations, constructor arrays, static keys, imported constants and spreads.\
Emits support string arrays, validator objects and null validators.

This JavaScript component needs no additional declaration file.

```javascript
import { defineComponent, h } from 'vue';

export const Rating = defineComponent({
  props: { value: { type: Number, required: true } },
  emits: {
    /** @param {number} value */
    change: value => typeof value === 'number',
  },
  setup(props, { emit }) {
    return () => h('button', { onClick: () => emit('change', props.value + 1) }, props.value);
  },
});
```

The generated function accepts `Rating(value = 1.0, onChange = { value -> … })`.\
If the only event information is `emits: ['change']`, `onChange` receives `Array<Any?>` to preserve all arguments.\
A single internal `emit(...)` call cannot establish the full public contract.

The [Babel parser](https://babeljs.io/docs/babel-parser) supports additional syntax such as Flow.\
That syntax would need a separate adapter alongside the TypeScript type checker.

KSP generates three pieces for each interface.

1. A `@JsModule` import selecting the named, default or CommonJS export.
2. An `XxxVue.definition` holding the original JavaScript component reference.
3. A `RenderGroup.Xxx(...)` function that translates arguments into Vue props, listeners and slots.

The external component keeps its own `props`, `emits`, `setup` and lifecycle.\
It runs without an extra Kotlin `Component` instance.\
KVUE omits unsupplied props from the VNode so Vue can apply the library's defaults and Boolean prop rules.

## Add an npm package

For Kotlin 2.5.0, add the dependency to `jsMain.dependencies`.

```kotlin
npm("element-plus", "2.14.7")
```

On Kotlin 2.3.21 or 2.4.x, use `implementation(npm("element-plus", "2.14.7"))`.\
Create `kvue.components.json` in the application module.

```json
{
  "libraries": [
    {
      "module": "element-plus",
      "package": "com.IceCreamQAQ.KVUE.js.elementplus",
      "exports": "*"
    }
  ]
}
```

Choose an `exports` form.

| Value | Result |
| --- | --- |
| `"*"` | Discover all supported component exports. |
| `["ElButton", "ElInput"]` | Generate only the listed components. |
| `{ "default": "DatePicker" }` | Give a default export a Kotlin name. |
| `{ "export=": "CommonJsWidget" }` | Select a TypeScript CommonJS `export =` declaration. |

By default, TypeScript looks for declarations first and falls back to the JavaScript entry via `allowJs`.\
Use `declarations` to point at a specific `.d.ts` file.\
To analyze JavaScript or TypeScript source directly, use `source`.

```json
{
  "libraries": [
    {
      "module": "some-vue-library",
      "source": "./node_modules/some-vue-library/dist/index.mjs",
      "package": "com.IceCreamQAQ.KVUE.js.widgets",
      "exports": "*"
    }
  ]
}
```

Paths are relative to the configuration file.\
If Gradle installs packages under `build/js/node_modules`, adjust the example to `./build/js/node_modules/...`.\
Choose only one of `source` and `declarations`. Both change the analysis input.\
The runtime `@JsModule` still imports from `module`.

Run these tasks from the application directory.\
For example, the [Element Plus demo](https://github.com/IceCream-QAQ/KVUE/blob/master/README.en.md#run-the-demo) can use the KVUE release from Maven Central.

```bash
./gradlew generateKvueJsComponents
./gradlew jsBrowserDistribution
```

Kotlin compilation also runs generation automatically.\
Keep the generated files out of version control.

| Path | Contents |
| --- | --- |
| `build/generated/kvue/js-components/kotlin` | Interfaces from declarations or source |
| `build/generated/ksp/js/jsMain/kotlin` | Imports, definitions and DSL functions generated by KSP |
| `build/generated/kvue/js-components/report.json` | Components, parameters, conversions, skipped exports, declaration files and source files |

The `analysis` and `source` fields identify each component's input.\
Source diagnostics include file names and lines.\
Optional `navigation` data records the actual export location, UTF-16 line and column, length and text.\
`moduleSource` records the statically resolved module entry.\
IDEA follows TypeScript symbols through re-exports without running library code.\
Reports with schema version 2 remain usable when older entries lack coordinates.

After you change the selection, the importer removes stale interfaces.\
Gradle tracks the configuration, Yarn lockfiles, TypeScript and explicit entries.\
`inputs.json` records discovered source files, declarations, package metadata and candidate paths.\
Changes to a re-export or a higher-priority declaration trigger regeneration.\
Unrelated package files and generated application JavaScript only matter if a declaration references them.

## Call the generated DSL

Use the imported Element Plus functions in a component's `body`.

```kotlin
import com.IceCreamQAQ.KVUE.js.elementplus.ElButton
import com.IceCreamQAQ.KVUE.js.elementplus.ElInput
import com.IceCreamQAQ.KVUE.provided
import com.IceCreamQAQ.KVUE.kvui.text

// text is a ref property of the current component.
override val body = RenderFun {
    ElButton(type = "primary", onClick = { println("clicked") }) {
        text("Save")
    }
    ElInput(
        modelValue = provided(text),
        onUpdateModelValue = { text = it },
    )
}
```

Because `modelValue` accepts null, `provided(text)` distinguishes a supplied value from an omitted argument.

Ordinary content fills the default slot.\
Use `slot("header") { … }` for a named slot, or `slots.header { … }` when KVUE knows the `$slots` names.\
Callable components and extra constructor signatures can supply those names too.\
You can chain `.slot("header") { … }` on the returned node.\
See [slot placement and execution](./slots.md#execution-order-and-placement).

If a component declares a `content` prop, KVUE names the Kotlin argument `contentProp` and preserves the original JavaScript key.\
This leaves `content` free for the default slot.

Follow the library's instructions for styles and global setup.\
Importing a component leaves `app.use(...)` and CSS loading to the application.\
For Element Plus, the global stylesheet is `element-plus/dist/index.css`.\
Service functions and installers need separate bindings.\
See the [Element Plus quick start](https://element-plus.org/en-US/guide/quickstart.html).

## Type mapping and component instances

The importer generates specific nodes, chainable event functions and public instance facades.

```kotlin
private val input = ElInputVue.ref()

// Inside a RenderGroup
ElInput(vModel = text).ref(input).onChange { value, event -> /* ... */ }
ElButton { text("Focus") }.onClick { input.value?.focus() }
```

Event parameter types follow the library declarations.\
For instance members, the importer prefers the public TypeScript type.\
Source analysis recognizes static `setupContext.expose({...})` calls, renamed or destructured `expose`, objects returned by `setup`, Options API methods and explicit expose lists.\
Conditional, repeated or unresolved calls produce diagnostics.\
Supply a declaration file for `data`, `computed` or values that require tracing arbitrary closures.

Optional method arguments use `OptionalProp<T>`.\
Omit them for JavaScript defaults, use `provided(null)` for explicit null and `provided(value)` otherwise.\
Rest parameters, overloads and generic methods can fall back to an argument array. The report records this widening.\
Calls preserve JavaScript's `this`.

Imported instance properties are read-only. Kotlin `@Expose var` generates a setter.\
Use `asDynamic()` for public members beyond the generated API.\
Functional components have no instance ref.\
KSP and IDEA share the generator, so completion and navigation are available before building.

| TypeScript | Kotlin |
| --- | --- |
| `string` or a union of string literals | `String` with `@JsDomain` checks for finite choices |
| `number` | `Double` |
| `boolean` | `Boolean` |
| Array or readonly array | `Array<T>` or `Array<out T>` |
| Record or intersection with known fields | Named `external interface` with a factory of the same name |
| Ordinary function | Kotlin function type |
| DOM event | Corresponding Kotlin type from `lib.dom`, or a known parent event type |
| Optional non-nullable prop | Nullable parameter where null omits the prop |
| Optional nullable prop | `OptionalProp<T?>` with `provided(null)` for explicit null |
| Rest event or callback prop | Adapter receiving all arguments in `Array<Any?>` |
| Mixed union or complex type | `Any` or `Any?` with diagnostics and constraints where the set of primitive values is known |

Pass native JavaScript objects or arrays for complex data. Use `jso(...)` if necessary.\
KVUE does not serialize Kotlin maps and lists automatically.

For a record with known fields, use its generated factory.\
The test component `Picker` shares one type parameter for the options, current value, update event and slot.

```kotlin
val entry = PickerEntry(label = "Beijing", value = "BJ")
var city = "BJ"
Picker(entries = arrayOf(entry), vModel = city) {
    slots.item { text(this.entry.label + value) }
}
```

The factory skips omitted optional fields and accepts `provided(null)` for an explicitly nullable field.\
Read-only array projections restrict writes in Kotlin while JavaScript receives the original array.\
Records have size and nesting limits.\
External interfaces do not validate objects at runtime.

For example, `{ value: T; label: string } & { disabled?: boolean }` retains `T` and the optional `disabled` field.\
Hyphenated keys become camel case in Kotlin.\
If both `ariaLabel` and `'aria-label'` exist, the second becomes `ariaLabel2`.\
The JavaScript keys stay intact. Check `name` and `memberName` in the report.\
Index signatures, construct signatures and conflicting required fields of type `never` cause a wider type.\
Narrow object union branches individually.

KVUE generates generics for unconstrained parameters with typed inputs.\
The report explains fallbacks for open `keyof R`, unsupported bounds and default types.\
For fixed keys or string unions, use a literal, a constant or an `if` or `when` where every branch is valid.\
Narrow `unknown` slot fields from `Any?` before use.\
Read other unresolved fields through `slotProps`.\
See [scoped slots](./slots.md#scoped-slots).

Explicit emits take precedence.\
Recognized `onXxx` props returning `void` also get chainable methods.\
Multiple registrations still produce a single JavaScript function.\
Callbacks with return values keep their signatures.\
For undeclared properties or events, call `property` or `listener` on the node.

In `report.json`, `diagnostics` lists individual entries.\
`diagnosticSummary` groups counts by module, component, member and reason.\
One member may have several diagnostics.

### Packages that only expose an ES module

Enable `useEsModules()` in the application and run `jsBrowserDistribution` to verify the production bundle.\
Keep importing components through `kvue.components.json` and load the library's CSS separately.

```kotlin
kotlin {
    js {
        useEsModules()
        browser()
        binaries.executable()
    }
}
```

Declare service functions in a separate Kotlin file.\
For example, the package `only-import` might also export `status(): string`.

```kotlin
@file:JsModule("only-import")
package sample

external fun status(): String
```

### Limits of source analysis

- Analysis follows declarative initialization and static constants.\
  For factories, runtime conditions, getters or props constructed by arbitrary calls, provide a `.d.ts` file.
- An unknown spread may replace earlier keys.\
  KVUE discards uncertain keys and keeps explicit keys that follow the spread.\
  Unknown constructor arrays widen to `Any?`.
- Direct assignments to metadata trigger conservative handling.\
  Analysis cannot track every alias, side effect or transformation in a bundled library.
- Use declarations for inherited members from `mixins` and `extends`.\
  The KMP importer has no dedicated parser for `.vue` files, Flow or custom bundler helpers. Vite projects can [import local .vue files](./guide/kjs.md#import-vue-components).
- JSDoc and declarations describe types without enforcing them at runtime.\
  Check the report for missing fields and widened types.

## Verify imports

From the repository root, run `./gradlew :js-component-importer:check`.\
The importer module's `generateKvueJsTestComponents` task handles its own fixtures in `tools/js-components/fixtures`.

The suite covers named, default, CommonJS and functional exports, instance identity, independent state, JavaScript defaults, explicit nulls, prop updates, rest arguments, scoped slots and actual Element Plus interactions.\
It also tests declaration precedence, JavaScript fallback, JSDoc, Boolean props, spreads, dynamic metadata and circular references.\
Some fixtures throw at module scope to catch accidental execution during analysis.
