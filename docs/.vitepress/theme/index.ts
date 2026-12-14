import type { Theme } from 'vitepress'
import DefaultTheme from 'vitepress/theme'
import LicenseFooter from './LicenseFooter.vue'
import { h } from 'vue'
import { useData, withBase } from 'vitepress'
import '@fontsource-variable/jetbrains-mono/wght.css'
import './style.css'

export default {
  extends: DefaultTheme,
  Layout() {
    const { theme, page, localeIndex } = useData()
    return h(DefaultTheme.Layout, null, {
      'nav-bar-content-after': () => {
        const path = page.value.relativePath
        if (page.value.isNotFound || path === 'playground.md') return
        const en = localeIndex.value === 'en'
        const target = path.replace(/^en\//, '').replace(/(^|\/)index\.md$/, '$1').replace(/\.md$/, '.html')
        const lang = en ? 'zh-CN' : 'en'
        return h('a', {
          class: 'kv-language', lang, hreflang: lang,
          href: withBase((en ? '/' : '/en/') + target)
        }, en ? '中文' : 'English')
      },
      'page-bottom': () => h(LicenseFooter),
      'doc-after': () => h(LicenseFooter),
      'nav-bar-title-after': () => h('span', { class: 'kv-version' }, 'v' + theme.value.version)
    })
  }
} satisfies Theme
