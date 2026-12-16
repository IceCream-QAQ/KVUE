# 第三方许可与来源

[文档与示例许可](./LICENSE.md) 说明了 KVUE 原创内容的使用条件。\
第三方材料的授权按其来源分别保留。

## 站点和示例

| 内容 | 来源与许可 |
| --- | --- |
| 站点与组件 | [VitePress](https://github.com/vuejs/vitepress/blob/main/LICENSE)、[Vue](https://github.com/vuejs/core/blob/main/LICENSE)、[Element Plus](https://github.com/element-plus/element-plus/blob/dev/LICENSE) 与 [Element Plus Icons](https://github.com/element-plus/element-plus-icons) 采用 MIT。 |
| 界面图标 | [Lucide](https://lucide.dev/license) 采用 ISC，源自 Feather 的部分采用 MIT。 |
| 字体 | [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono/blob/master/OFL.txt) 与 [Inter](https://github.com/rsms/inter/blob/master/LICENSE.txt) 采用 SIL Open Font License 1.1。 |
| Kotlin 与 API 页面 | [Kotlin](https://github.com/JetBrains/kotlin/blob/master/license/README.md) 和 [Dokka](https://github.com/Kotlin/dokka) 的主要许可为 Apache-2.0，其附带材料保留各自的许可。 |
| 构建工具 | [Shiki](https://github.com/shikijs/shiki)、[beautiful-mermaid](https://github.com/lukilabs/beautiful-mermaid) 和 [ELK](https://github.com/kieler/elkjs) 用于生成代码高亮和图表。ELK 采用 EPL-2.0。 |

<script setup>
import { withBase } from 'vitepress'
</script>

<p>查看站点随附的<a :href="withBase('/licenses/THIRD-PARTY-NOTICES.txt')">第三方许可全文</a>和 <a :href="withBase('/licenses/NOTICE.txt')">KVUE 声明</a>。<br>
独立 HTML 可在页面底部展开许可文本。</p>

## Vue 标志

Vue.js 标志由 Evan You 设计。本站的 KVUE 图标调整了原标志的圆角和配色。\
原标志与该改编图形依照 [Vue 美术资产使用条件](https://github.com/vuejs/art/blob/master/README.md) 和 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) 使用。\
KVUE 是独立项目，未声明与 Vue 官方存在隶属或背书关系。

## 可选的浏览器编译器

JavaScript 模拟预览和实时诊断可独立使用。\
启用 K2 的站点在用户选择 K2 编译时才下载编译器。\
离线 HTML 不含编译器镜像。

[LiveCodes 的 Kotlin WASM 包](https://github.com/live-codes/browser-kotlin/tree/main/packages/kotlin-wasm) 的自有代码采用 Apache-2.0。\
编译器镜像包含 Oracle GraalVM 运行时代码，适用 [GraalVM Free Terms and Conditions](https://www.oracle.com/downloads/licenses/graal-free-license.html) 和适用的单独条款。\
生成的加载器文件头另标有 GPLv2 和 Classpath 例外。

收到编译器包后，请连同 `playground/` 下的许可、声明和源代码来源信息一起保留。\
计划修改镜像、收费分发、捆绑销售或提供相关收费服务前，请先核实相应权利。\
详见 [GraalVM 官方 FAQ](https://www.graalvm.org/faq/)。
