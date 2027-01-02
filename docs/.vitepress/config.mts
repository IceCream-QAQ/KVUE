import { defineConfig } from 'vitepress'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { renderMermaidSVG } from 'beautiful-mermaid'

const base = process.env.DOCS_BASE || '/'
const repo = 'https://github.com/IceCream-QAQ/KVUE'
const version = readFileSync(new URL('../../gradle/kvue.version', import.meta.url), 'utf8').trim()
const publicDir = fileURLToPath(new URL('../examples/build/public/', import.meta.url))

export default defineConfig({
  title: 'KVUE',
  description: '用 Kotlin/JS 编写 Vue 3 组件。通过 KMP 和 Gradle 或 KJS 和 Vite 接入 KVUE，学习响应式状态、类型安全的绑定与组件开发。',
  lang: 'zh-CN',
  base,
  head: [['link', { rel: 'icon', type: 'image/svg+xml', href: base + 'kvue.svg' }]],
  vite: { publicDir },
  srcExclude: [
    'examples/**', 'node_modules/**',
    // Keep release instructions in the repository, outside the user guide and search index.
    'ci-and-publishing.md', 'cnb-ci.md', 'jetbrains-marketplace.md'
  ],
  lastUpdated: false,
  // The theme links matching pages directly. The Playground has no English route.
  locales: {
    root: {
      label: '',
      lang: 'zh-CN',
      themeConfig: {
        nav: [
          { text: '指南', link: '/guide/start', activeMatch: '^/(guide/|slots|directives|vue-js-components)' },
          { text: 'API 参考', link: '/api/', activeMatch: '^/api/' },
          { text: '示例', link: '/examples' },
          { text: 'Playground', link: '/playground' },
          { text: 'IDE 集成', link: '/ide-and-build', activeMatch: '^/(new-project|ide-and-build)' }
        ],
        sidebar: [
          { text: '开始使用', items: [
            { text: '快速开始', link: '/guide/start' },
            { text: 'KMP · IDEA 项目向导', link: '/new-project' },
            { text: 'KJS · npm 与 Vite', link: '/guide/kjs' },
            { text: 'IDE 与构建集成', link: '/ide-and-build' },
            { text: '交互示例', link: '/examples' },
            { text: 'Playground', link: '/playground' }
          ] },
          { text: '组件开发', items: [
            { text: '编写组件', link: '/guide/components' },
            { text: '属性与事件', link: '/guide/props' },
            { text: '状态与双向绑定', link: '/guide/binding' },
            { text: '插槽', link: '/slots' },
            { text: '指令与内置组件', link: '/directives-and-builtins' },
            { text: '接入第三方组件', link: '/vue-js-components' }
          ] },
          { text: 'API 参考', items: [
            { text: 'API 索引', link: '/api/' },
            { text: '运行时与 Vue API', link: '/api/runtime' },
            { text: 'KVUI 标准元素', link: '/api/kvui' }
          ] }
        ],
        outline: { level: [2, 3], label: '本页目录' },
        docFooter: { prev: '上一篇', next: '下一篇' },
        sidebarMenuLabel: '文档目录', returnToTopLabel: '返回顶部', skipToContentLabel: '跳到正文',
        darkModeSwitchLabel: '外观', lightModeSwitchTitle: '切换浅色模式', darkModeSwitchTitle: '切换深色模式',
        notFound: { title: '页面不存在', quote: '这个地址可能已经变更。可以搜索文档，或从快速开始重新出发。', linkLabel: '返回首页', linkText: '返回首页' }
      }
    },
    en: {
      label: '',
      lang: 'en',
      description: 'Build Vue 3 components in Kotlin/JS with KMP and Gradle or KJS and Vite. Learn reactivity, typed bindings and Vue interop.',
      themeConfig: {
        outline: { level: [2, 3], label: 'On this page' },
        nav: [
          { text: 'Guide', link: '/en/guide/start', activeMatch: '^/en/(guide/|slots|directives|vue-js-components)' },
          { text: 'API', link: '/en/api/', activeMatch: '^/en/api/' },
          { text: 'Examples', link: '/en/examples' },
          { text: 'Playground (中文)', link: '/playground' },
          { text: 'IDE & build', link: '/en/ide-and-build', activeMatch: '^/en/(new-project|ide-and-build)' }
        ],
        sidebar: [
          { text: 'Getting started', items: [
            { text: 'Quick start', link: '/en/guide/start' },
            { text: 'KMP · IDEA wizard', link: '/en/new-project' },
            { text: 'KJS · npm and Vite', link: '/en/guide/kjs' },
            { text: 'IDE and build integration', link: '/en/ide-and-build' },
            { text: 'Interactive examples', link: '/en/examples' },
            { text: 'Playground (中文)', link: '/playground' }
          ] },
          { text: 'Components', items: [
            { text: 'Write a component', link: '/en/guide/components' },
            { text: 'Props and events', link: '/en/guide/props' },
            { text: 'State and two-way binding', link: '/en/guide/binding' },
            { text: 'Slots', link: '/en/slots' },
            { text: 'Directives and built-ins', link: '/en/directives-and-builtins' },
            { text: 'Import Vue components', link: '/en/vue-js-components' }
          ] },
          { text: 'API reference', items: [
            { text: 'API index', link: '/en/api/' },
            { text: 'Runtime and Vue APIs', link: '/en/api/runtime' },
            { text: 'KVUI HTML elements', link: '/en/api/kvui' }
          ] }
        ]
      }
    }
  },
  themeConfig: {
    logo: '/kvue.svg',
    version,
    socialLinks: [{ icon: 'github', link: repo, ariaLabel: 'GitHub' }],
    search: {
      provider: 'local',
      options: {
        locales: {
          root: {
            translations: {
              button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
              modal: {
                displayDetails: '显示详细内容', resetButtonTitle: '清空搜索', backButtonTitle: '返回',
                noResultsText: '没有找到相关内容',
                footer: { selectText: '选择', navigateText: '切换', closeText: '关闭' }
              }
            }
          }
        },
        miniSearch: {
          // Use the same words at index and query time, including Chinese technical terms.
          options: {
            tokenize: function (input: string) {
              const tokens = input.match(/[a-zA-Z0-9_]+|\p{Script=Han}+/gu) || []
              return tokens.flatMap((word) => {
                if (!/^\p{Script=Han}/u.test(word) || word.length < 3) return [word]
                return Array.from({ length: word.length - 1 }, (_, i) => word.slice(i, i + 2))
              })
            }
          },
          searchOptions: { prefix: true, boost: { title: 4, titles: 2 } }
        }
      }
    }
  },
  markdown: {
    theme: { light: 'github-light', dark: 'github-dark' },
    config(md) {
      // Retain GitHub's repository-relative links in source Markdown.
      md.core.ruler.after('inline', 'kvue-source-links', (state) => {
        for (const block of state.tokens) {
          for (const t of block.children || []) {
            if (t.type !== 'link_open') continue
            const href = t.attrGet('href') || ''
            if (href.startsWith('../docs/')) {
              t.attrSet('href', '/' + href.slice(8))
            } else if (href.startsWith('../') && !state.env.relativePath?.includes('/')) {
              // Only top-level pages leave the docs tree with a single "../".
              t.attrSet('href', repo + '/blob/master/' + href.slice(3))
            } else if (href.startsWith('src/') && state.env.relativePath === 'api/kvui.md') {
              t.attrSet('href', repo + '/blob/master/kvui/' + href)
            }
          }
        }
      })
      const originalFence = md.renderer.rules.fence!
      md.renderer.rules.fence = (tokens, i, ...args) => {
        const block = tokens[i]
        if (block.info.trim() !== 'mermaid') return originalFence(tokens, i, ...args)
        const svg = renderMermaidSVG(block.content, {
          bg: '#ffffff', fg: '#262638', accent: '#7357d5', transparent: true
        }).replace(/@import[^;]+;/g, '')
        const alt = args[1].relativePath?.startsWith('en/') ? 'Build process diagram' : '技术流程图'
        return '<div class="kv-flow" tabindex="0"><img alt="' + alt + '" src="data:image/svg+xml;base64,' +
          Buffer.from(svg).toString('base64') + '"></div>'
      }
    }
  }
})
