import type { Theme } from 'vitepress'
import DefaultTheme from 'vitepress/theme'
import LicenseFooter from './LicenseFooter.vue'
import { h } from 'vue'
import { useData } from 'vitepress'
import '@fontsource-variable/jetbrains-mono/wght.css'
import './style.css'

export default {
  extends: DefaultTheme,
  Layout() {
    const { theme } = useData()
    return h(DefaultTheme.Layout, null, {
      'page-bottom': () => h(LicenseFooter),
      'doc-after': () => h(LicenseFooter),
      'nav-bar-title-after': () => h('span', { class: 'kv-version' }, 'v' + theme.value.version)
    })
  }
} satisfies Theme
