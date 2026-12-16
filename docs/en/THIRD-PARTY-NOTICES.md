<script setup>
import { withBase } from 'vitepress'
</script>

# Third-party notices

See [Documentation and example licenses](./LICENSE.md) for KVUE's original work.\
Third-party materials retain their own terms.

## Site and examples

| Material | Sources and licenses |
| --- | --- |
| Site and components | [VitePress](https://github.com/vuejs/vitepress/blob/main/LICENSE), [Vue](https://github.com/vuejs/core/blob/main/LICENSE), [Element Plus](https://github.com/element-plus/element-plus/blob/dev/LICENSE) and [Element Plus Icons](https://github.com/element-plus/element-plus-icons) use MIT. |
| Icons | [Lucide](https://lucide.dev/license) uses ISC. Portions derived from Feather use MIT. |
| Fonts | [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono/blob/master/OFL.txt) and [Inter](https://github.com/rsms/inter/blob/master/LICENSE.txt) use SIL Open Font License 1.1. |
| Kotlin and API pages | [Kotlin](https://github.com/JetBrains/kotlin/blob/master/license/README.md) and [Dokka](https://github.com/Kotlin/dokka) primarily use Apache-2.0. Bundled materials retain their own licenses. |
| Build tools | [Shiki](https://github.com/shikijs/shiki), [beautiful-mermaid](https://github.com/lukilabs/beautiful-mermaid) and [ELK](https://github.com/kieler/elkjs) provide highlighting and diagrams. ELK uses EPL-2.0. |

Read the <a :href="withBase('/licenses/THIRD-PARTY-NOTICES.txt')">bundled license texts</a> and <a :href="withBase('/licenses/NOTICE.txt')">KVUE notice</a>.\
In the standalone HTML, expand the notices at the bottom of the page.

## Vue logo

Evan You designed the Vue.js logo.\
KVUE adapts the corner radii and colors under the [Vue artwork terms](https://github.com/vuejs/art/blob/master/README.md) and [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).\
KVUE is an independent project and claims no affiliation with or endorsement by Vue.

## Optional browser compiler

JavaScript preview and live diagnostics can run independently.\
Sites with K2 enabled download the compiler only when the user selects K2.\
The standalone HTML omits the compiler image.

The original code in the [LiveCodes Kotlin WASM package](https://github.com/live-codes/browser-kotlin/tree/main/packages/kotlin-wasm) uses Apache-2.0.\
The compiler image contains Oracle GraalVM runtime code covered by the [GraalVM Free Terms and Conditions](https://www.oracle.com/downloads/licenses/graal-free-license.html) and applicable separate terms.\
The generated loader header also specifies GPLv2 with the Classpath exception.

Keep the licenses, notices and source information under `playground/` with the compiler package.\
Check the applicable rights before modifying the image, distributing it for a fee, bundling it for sale or offering related paid services.\
See the [GraalVM FAQ](https://www.graalvm.org/faq/).
