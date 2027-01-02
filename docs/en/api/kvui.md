# KVUI HTML elements

KVUI provides typed HTML elements for Kotlin/JS. Both setups use `import com.IceCreamQAQ.KVUE.kvui.*`.

## Add KVUI

For [KJS with Vite](../guide/kjs.md), `@icecreamqaq/kvue` includes KVUI and the compiler plugin. Import the elements directly.

For [KMP with Gradle](../guide/start.md#add-kvue-to-an-existing-project), add KVUI to the JS target using the KVUE Gradle plugin's version.

```kotlin
kotlin {
    sourceSets {
        jsMain.dependencies {
            implementation("com.icecreamqaq.kvue:kvui:${kvue.version.get()}")
        }
    }
}
```

KVUI brings in `kvue-runtime` and the Kotlin DOM API.\
The tag functions ship as compiled Kotlin extensions, so your IDE supports code completion and navigation without waiting for KSP to generate declarations.\
The KVUE compiler plugin expands `vModel` and `bindModelValue`. KMP loads it through the `com.icecreamqaq.kvue` Gradle plugin and KJS through the npm package.

## Render HTML

### Pass text directly

Starting with `0.0.2`, common tags such as `p`, `span`, `div`, `button`, `h1`–`h6`, `li` and `td` accept a string directly.\
Pass the text first or use `content =`. Use named arguments for other attributes.

```kotlin
p("Hello, $name!", id = "greeting")
span(content = "$count items")
button("Add one", onClick = { count++ })
div(className = "summary") {
    text("Total ")
    strong("¥$total")
}
```

Choose one form of content per tag. To mix text and child elements, use a trailing block and call `text(...)` inside it.\
A string argument is evaluated when you call the tag. In `p { text(name) }`, the block reads `name` when KVUI builds the children.\
Both forms display markup as plain text. An empty string creates an empty text node, while `p()` has no children.

**Upgrading from 0.0.1**? Change `div("container")` to `div(id = "container")` if you meant to set the ID.\
On `0.0.1`, use `div { text("Body") }` to display text.\
The shorthand applies only to KVUI tags with a string overload. Third-party components keep their own content APIs.

### Combine form controls

```kotlin
import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.kvui.*

@VueComponent
class Editor : Component() {
    private var name by ref("")
    private var enabled by ref(true)

    override val body = RenderFun {
        div(className = "editor", attributes = mapOf("data-testid" to "editor")) {
            label("Name", htmlFor = "name")
            input(id = "name", vModel = name, placeholder = "Enter your name")
            label {
                input(type = "checkbox", bindModelValue = enabled)
                text("Allow saving")
            }
            button("Save $name", type = "button", disabled = !enabled, onClick = { name = "KVUI" })
        }
    }
}
```

KVUI covers 111 HTML tags, 54 of which have a string overload.\
Examples include `div`, `span`, `p`, `h1`–`h6`, `main`, `section`, `ul`, `li`, `table`, `tr`, `td`, `input`, `button`, `textarea`, `select`, `option` and `img`.\
Use Kotlin backticks for tags whose names are keywords, such as `` `object` `` and `` `var` ``.\
See [Html.kt](https://github.com/IceCream-QAQ/KVUE/blob/master/kvui/src/main/kotlin/com/IceCreamQAQ/KVUE/kvui/Html.kt) for the full list.

Each call creates a Vue VNode using the tag name, with no extra component instance.\
A trailing lambda builds the children. The result is an `ElementNode` that supports calls such as `.property(...)`.\
`text(...)` displays HTML markup as plain text.\
Void elements such as `input`, `img` and `br` take no content block. Set the contents of `textarea` through `value` or a binding.

## Attributes and events

- Common parameters include `id`, `className`, `style`, `title`, `hidden`, `role`, `tabIndex`, `key` and event handlers.\
  `style` accepts a CSS string.
- Tag-specific parameters include `a(href = ...)`, `img(src = ..., alt = ...)`, `input(disabled = ..., maxLength = ...)` and `label(htmlFor = ...)`.
- `onClick` receives a `MouseEvent`.\
  Keyboard and focus handlers receive `KeyboardEvent` and `FocusEvent`.\
  Handlers such as `onInput`, `onChange` and `onSubmit` receive a DOM `Event`.\
  Call `preventDefault()` or `stopPropagation()` directly.
- A null optional parameter omits the attribute. KVUI preserves `false`, `0` and empty strings.\
  Use `attributes: Map<String, Any?>` for other native attributes, `data-*`, `aria-*` or events.\
  A non-null explicit argument wins over a matching map entry.\
  Vue handles null values in the map.
- Vue uses `key` for node identity. Browser defaults apply to buttons and forms.\
  Use `type = "button"` for a button that should not submit a form.

For a custom element or a tag without a helper, use `element`.

```kotlin
element("my-widget", attributes = mapOf("caption" to "Hello")) {
    text("Content")
}
```

## Native form bindings

On `input`, `textarea` and `select`, use either `vModel` or its alias `bindModelValue`.\
For manual control, supply `modelValue = provided(value)` and `onUpdateModelValue = { … }`.\
`provided(null)` represents an explicit null.\
An update callback alone is invalid.\
Without a binding, you can manage `value`, `checked`, `onInput` and `onChange` yourself.

KVUI uses Vue's `withDirectives` and `vModelDynamic` to preserve native form behavior.

| Element | Typical state | Behavior |
| --- | --- | --- |
| Text input or textarea | `String` or `String?` | Updates on input, waiting for composition to finish. Null displays as an empty string. |
| Single checkbox | `Boolean` | Updates the checked state on change. |
| Checkbox group | A JS array such as `Array<String>` | Adds or removes each checkbox's value. |
| Radio button | Type of `value` | Writes the selected option's value. |
| Single select | Type of the option value | Writes the selected value on change. |
| Multiple select | A JS array such as `Array<String>` | Writes an array of selected values. Use Kotlin `Array` here instead of `List` or `Set`. |

For radio buttons and checkboxes, `value` identifies an option. `modelValue` holds the current state.\
File inputs do not support model bindings. Read files in `onChange`.

```kotlin
input(vModel = name, modelModifiers = ModelModifiers(lazy = true, trim = true))
select(vModel = selected, multiple = true) {
    option("Kotlin", value = "kotlin")
    option("Vue", value = "vue")
}
```

`ModelModifiers` provides `lazy`, `trim` and `number`. Vue applies them according to the element.\
An input with `type = "number"` already attempts numeric conversion.\
An empty or invalid field can still yield a string.\
Choose a state type that can hold both, such as `Any?`.

The binding argument is `Any?` because native forms vary by type, option value and `multiple`.\
The compiler converts the result to the target type on write.\
It and the IDE check writability, setter access and argument conflicts.\
The actual value returned by the browser still depends on the input.

See Vue's [form binding guide](https://vuejs.org/guide/essentials/forms.html) and [withDirectives reference](https://vuejs.org/api/render-function.html#withdirectives).

## Maintenance

The repository tracks `Html.kt`.\
After changing the tag, attribute or event lists, regenerate it from the repository root.

```bash
node kvui/tools/generate.cjs
```

`:kvui:checkKvuiElements` detects stale generated code. Both `:kvui:check` and the root `check` run this task.\
Consumer builds use the compiled library.\
Run `./gradlew :kvui:jsBrowserTest` to test attributes, events, escaping, keys, composition input, bindings and modifiers.
