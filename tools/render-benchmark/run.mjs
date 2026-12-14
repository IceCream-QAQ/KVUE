import { execFileSync, spawnSync } from 'node:child_process'
import { writeFile } from 'node:fs/promises'
import { cpus } from 'node:os'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'
import { build, preview } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueJsx from '@vitejs/plugin-vue-jsx'

const root = fileURLToPath(new URL('.', import.meta.url))
const args = process.argv.slice(2)
const steady = args.includes('--steady')
const requested = args.filter(arg => arg !== '--steady')
const sizes = requested.length ? requested.map(Number) : [100, 1000]
if (sizes.some(n => !Number.isSafeInteger(n) || n < 10 || n % 10)) {
  throw new Error('Row counts must be positive multiples of 10')
}
const warmup = steady ? 60 : 12
const rounds = steady ? 180 : 36
const metrics = steady
  ? { steady: 'repeated selection (DOM + layout)' }
  : { dom: 'DOM', layout: 'DOM + layout', render: 'render() only' }
const variants = ['Template', 'JSX', 'KVUE']
const orders = [[0, 1, 2], [2, 1, 0], [1, 2, 0], [0, 2, 1], [2, 0, 1], [1, 0, 2]]

function summarize(samples) {
  const summary = {}
  for (const stage of Object.keys(samples.Template[0])) {
    const stats = {}
    for (const variant of variants) {
      const times = samples[variant].map(s => s[stage]).sort((a, b) => a - b)
      const mid = times.length / 2
      stats[variant] = {
        median: (times[mid - 1] + times[mid]) / 2,
        p90: times[Math.ceil(times.length * 0.9) - 1],
      }
    }
    // A very small table can be faster than the browser timer's resolution.
    const ratio = baseline => baseline.median > 0 ? stats.KVUE.median / baseline.median : null
    summary[stage] = { ...stats, vsTemplate: ratio(stats.Template), vsJSX: ratio(stats.JSX) }
  }
  return summary
}

function print({ size, metric, summary }) {
  console.log(`\n${size} rows, ${metrics[metric]}, median / P90 (ms)`)
  console.table(Object.fromEntries(Object.entries(summary).map(([stage, stats]) => {
    const row = {}
    for (const variant of variants) {
      const { median, p90 } = stats[variant]
      row[variant] = `${median.toFixed(3)} / ${p90.toFixed(3)}`
    }
    const ratio = value => value === null ? 'n/a' : value.toFixed(2) + '×'
    row['KVUE / Template'] = ratio(stats.vsTemplate)
    row['KVUE / JSX'] = ratio(stats.vsJSX)
    return [stage, row]
  })))
}

async function benchmark(browser, url, size, metric) {
  // Separate contexts avoid charging one implementation for another's garbage collection.
  const pages = []
  const samples = {}
  let vueVersion
  for (const variant of variants) {
    const page = await browser.newPage()
    await page.goto(url)
    vueVersion = await page.evaluate(options => window.prepare(options), { variant, size, metric })
    pages.push(page)
    samples[variant] = []
  }
  for (let i = 0; i < warmup + rounds; i++) {
    for (const index of orders[i % orders.length]) {
      const times = await pages[index].evaluate(() => window.sample())
      if (i >= warmup) samples[variants[index]].push(times)
    }
  }
  for (const page of pages) {
    if (metric === 'steady') await page.evaluate(() => window.finish())
    await page.close()
  }
  return { size, metric, vueVersion, summary: summarize(samples), samples }
}

const windows = process.platform === 'win32'
const tasks = ['-q', '--max-workers=2', '-Pkvue.benchmark=true', ':render-benchmark:jsProductionExecutableCompileSync']
execFileSync(windows ? 'cmd.exe' : './gradlew', windows ? ['/c', 'gradlew.bat', ...tasks] : tasks, {
  cwd: new URL('../../', import.meta.url), stdio: 'inherit',
})

const config = {
  root,
  configFile: false,
  resolve: { dedupe: ['vue'] },
  build: { outDir: 'build/web' },
  preview: {
    host: '127.0.0.1',
    port: 0,
    // High-resolution performance.now() for short updates.
    headers: { 'Cross-Origin-Opener-Policy': 'same-origin', 'Cross-Origin-Embedder-Policy': 'require-corp' },
  },
}
await build({ ...config, plugins: [vue(), vueJsx()] })
const server = await preview(config)
let browser
try {
  const url = `http://127.0.0.1:${server.httpServer.address().port}/`
  browser = await chromium.launch(process.env.CHROME_BIN
    ? { executablePath: process.env.CHROME_BIN }
    : { channel: 'chrome' })
  const report = {
    date: new Date().toISOString(), chrome: browser.version(), cpu: cpus()[0]?.model,
    head: spawnSync('git', ['rev-parse', '--short', 'HEAD'], { cwd: root, encoding: 'utf8' }).stdout?.trim(),
    platform: process.platform, arch: process.arch, warmup, rounds, results: [],
  }
  console.log(`Chrome ${report.chrome}, ${report.cpu}, ${warmup} warmup + ${rounds} measured`)
  for (const size of sizes) {
    for (const metric of Object.keys(metrics)) {
      const result = await benchmark(browser, url, size, metric)
      report.results.push(result)
      print(result)
    }
  }
  const output = steady ? 'build/steady.json' : 'build/results.json'
  await writeFile(new URL(output, import.meta.url), JSON.stringify(report, null, 2) + '\n')
  console.log('Saved', output)
} finally {
  await browser?.close()
  await server.close()
}
