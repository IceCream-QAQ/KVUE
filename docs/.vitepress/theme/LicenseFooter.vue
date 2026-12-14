<script setup lang="ts">
import { useData, withBase } from 'vitepress'
const { localeIndex } = useData()
</script>

<template>
  <footer v-if="localeIndex === 'en'" class="kv-footer">
    <span>KVUE · IceCream and contributors</span>
    <nav aria-label="Licenses and feedback">
      <a :href="withBase('/en/LICENSE.html')">Docs CC BY 4.0</a>
      <a :href="withBase('/licenses/Apache-2.0.txt')">Code Apache-2.0</a>
      <a :href="withBase('/en/THIRD-PARTY-NOTICES.html')">Third-party notices</a>
      <a href="https://github.com/IceCream-QAQ/KVUE/issues">Report an issue</a>
    </nav>
  </footer>
  <footer v-else class="kv-footer">
    <span>KVUE · IceCream 与贡献者</span>
    <nav aria-label="授权与反馈">
      <a :href="withBase('/LICENSE.html')">原创文档 CC BY 4.0</a>
      <a :href="withBase('/licenses/Apache-2.0.txt')">代码 Apache-2.0</a>
      <a :href="withBase('/THIRD-PARTY-NOTICES.html')">第三方许可</a>
      <a href="https://github.com/IceCream-QAQ/KVUE/issues">反馈问题</a>
    </nav>
  </footer>
</template>
