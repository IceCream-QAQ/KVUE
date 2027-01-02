<script setup lang="ts">
import { computed } from 'vue'
import { useData, withBase } from 'vitepress'
import { BookOpen, Braces, Boxes, CodeXml, Terminal, Layers } from 'lucide-vue-next'
import LiveDemo from './LiveDemo.vue'

const { localeIndex } = useData()
const en = computed(() => localeIndex.value === 'en')
const pageUrl = (path: string) => withBase((en.value ? '/en' : '') + path)
const groups = computed(() => en.value ? [
  { title: 'Getting started', icon: Terminal, tone: 'violet', links: [
    ['KMP with Gradle', '/guide/start.html'], ['KJS with Vite', '/guide/kjs.html'], ['Your first component', '/guide/components.html']
  ] },
  { title: 'Components', icon: Layers, tone: 'blue', links: [
    ['Props and events', '/guide/props.html'], ['Two-way binding', '/guide/binding.html'], ['Named and scoped slots', '/slots.html']
  ] },
  { title: 'API reference', icon: Braces, tone: 'mint', links: [
    ['Reactivity and lifecycle', '/api/runtime.html'], ['KVUI HTML elements', '/api/kvui.html'], ['Directives and built-ins', '/directives-and-builtins.html']
  ] },
  { title: 'Tools and libraries', icon: Boxes, tone: 'amber', links: [
    ['Import Vue components', '/vue-js-components.html'], ['Kotlin compatibility', '/ide-and-build.html#kotlin-compatibility'], ['Gradle plugin', '/ide-and-build.html#gradle-plugin']
  ] }
] : [
  { title: '快速上手', icon: Terminal, tone: 'violet', links: [
    ['KMP 与 Gradle', '/guide/start.html'], ['KJS 与 Vite', '/guide/kjs.html'], ['第一个组件', '/guide/components.html']
  ] },
  { title: '组件开发', icon: Layers, tone: 'blue', links: [
    ['属性与事件', '/guide/props.html'], ['双向绑定', '/guide/binding.html'], ['具名与作用域插槽', '/slots.html']
  ] },
  { title: 'API 参考', icon: Braces, tone: 'mint', links: [
    ['响应式与生命周期', '/api/runtime.html'], ['KVUI 标准元素', '/api/kvui.html'], ['指令与内置组件', '/directives-and-builtins.html']
  ] },
  { title: '工具与生态', icon: Boxes, tone: 'amber', links: [
    ['导入第三方组件', '/vue-js-components.html'], ['Kotlin 兼容性', '/ide-and-build.html#kotlin-兼容性'], ['Gradle 插件', '/ide-and-build.html#gradle-插件做了什么']
  ] }
])
</script>

<template>
  <main class="kv-landing">
    <div class="kv-hero">
      <div class="kv-intro">
        <div class="kv-eyebrow">
          <span class="kv-kt-logo" aria-hidden="true"></span>Kotlin/JS
          <span class="kv-cross" aria-hidden="true">×</span>
          <svg aria-hidden="true" width="18" height="16" viewBox="0 0 24 21"><path fill="#41b883" d="M0 0h5l7 12 7-12h5L12 21z"/><path fill="currentColor" d="M5 0h4l3 5 3-5h4l-7 12z"/></svg>Vue 3
        </div>
        <template v-if="en">
          <h1>Build <span class="kv-vue">Vue</span> components<br>with <span class="kv-kotlin">Kotlin</span></h1>
          <p>Write typed props, events and slots in Kotlin. Run your components with KMP and Gradle or KJS and Vite.</p>
        </template>
        <template v-else>
          <h1>用 <span class="kv-kotlin">Kotlin</span><br>编写 <span class="kv-vue">Vue</span> 组件</h1>
          <p>用 Kotlin 为属性、事件和插槽声明类型。<br class="kv-break">同一份组件可用于 KMP + Gradle 和 KJS + Vite。</p>
        </template>
        <div class="kv-actions">
          <a class="kv-primary" :href="pageUrl('/guide/start.html')"><BookOpen :size="18" />{{ en ? 'Get started' : '快速开始' }}</a>
          <a class="kv-secondary" :href="pageUrl('/examples.html')"><CodeXml :size="19" />{{ en ? 'Examples' : '查看示例' }}</a>
        </div>
      </div>
      <div class="kv-stage">
        <LiveDemo :names="['Counter', 'Greeting']" />
      </div>
    </div>
    <section class="kv-directory">
      <h2>{{ en ? 'Explore the docs' : '文档导航' }}</h2>
      <div class="kv-groups">
        <section v-for="group of groups" :key="group.title" :class="['kv-group', group.tone]">
          <h3><span><component :is="group.icon" :size="21" :stroke-width="1.85" /></span>{{group.title}}</h3>
          <ul>
            <li v-for="[title, path] in group.links" :key="path"><a :href="pageUrl(path)">{{ title }}</a></li>
          </ul>
        </section>
      </div>
    </section>
  </main>
</template>
