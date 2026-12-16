import { appendFileSync, accessSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { Makers } from '@edgeone/makers-sdk'
import { deployDocs } from './deploy.mjs'

const directory = fileURLToPath(new URL('../../docs/.vitepress/dist/', import.meta.url))
const token = process.env.EDGEONE_API_TOKEN?.trim()
if (!token) throw new Error('Missing EDGEONE_API_TOKEN in GitHub Actions secrets')
accessSync(join(directory, 'index.html'))

// The token belongs to the China workspace. The project area is independent.
// deployDocs owns the backoff budget, including the upload-credential request.
const makers = new Makers({ token, region: 'china', retries: 0 })
console.log(`EdgeOne API region: ${makers.region}`)
const result = await deployDocs(makers, {
  name: process.env.EDGEONE_PROJECT_NAME,
  area: process.env.EDGEONE_PROJECT_AREA?.trim() || undefined,
  directory
})
const message = `EdgeOne ${result.env} · ${result.deploymentId}`
console.log(message)
if (process.env.GITHUB_STEP_SUMMARY) {
  // The repository is public. Leave temporary signed access URLs in the console.
  const url = result.previewUrl && new URL(result.previewUrl)
  const link = url?.protocol === 'https:' && !url.search && !url.username && !url.password
    ? `[打开文档站](${url.href})` : '请在 EdgeOne 控制台的部署记录中打开站点。'
  appendFileSync(process.env.GITHUB_STEP_SUMMARY, `### ${message}\n\n${link}\n`)
}
