import { readFileSync } from 'node:fs'
import { basename } from 'node:path'
import { createHighlighter } from 'shiki'

export default {
  watch: ['../../examples/src/jsMain/kotlin/*.kt'],
  async load(files: string[]) {
    const highlighter = await createHighlighter({ langs: ['kotlin'], themes: ['one-dark-pro'] })
    try {
      return Object.fromEntries(files.filter(file => !file.endsWith('Exports.kt')).map(file => {
        const source = readFileSync(file, 'utf8').trim()
        const code = source.slice(source.indexOf('@VueComponent'))
        const html = highlighter.codeToHtml(code, { lang: 'kotlin', theme: 'one-dark-pro' })
        return [basename(file, '.kt'), { source, html }]
      }))
    } finally {
      highlighter.dispose()
    }
  }
}
