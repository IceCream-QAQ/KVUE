import assert from 'node:assert/strict'
import test from 'node:test'
import { deployDocs } from './deploy.mjs'

const options = { name: 'kvue-docs', directory: 'docs/.vitepress/dist' }
const project = { name: options.name, projectId: 'test-id', provider: 'Upload' }

function workspace({ existing = true, history = [], status = 'Success' } = {}) {
  const uploads = []
  const creations = []
  const waits = []
  const makers = {
    projects: {
      async list({ name }) {
        assert.equal(name, options.name)
        return existing ? { items: [project], total: 1 } : { items: [], total: 0 }
      },
      async create(config) {
        creations.push(config)
        existing = true
        return { projectId: project.projectId }
      }
    },
    deployments: {
      async *listAll({ projectId, order }) {
        assert.equal(projectId, project.projectId)
        assert.equal(order.direction, 'desc')
        yield* [...history].reverse()
      },
      async deploy({ onUploadProgress, ...input }) {
        uploads.push(input)
        onUploadProgress()
        const record = { env: input.env, status, deploymentId: String(uploads.length) }
        history.push(record)
        return { deploymentId: record.deploymentId }
      },
      async wait({ projectId, deploymentId, timeout }) {
        assert.equal(projectId, project.projectId)
        assert.ok(timeout > 0 && timeout <= 900)
        waits.push(deploymentId)
        return history.find(record => record.deploymentId === deploymentId)
      }
    }
  }
  return { makers, uploads, creations, waits }
}

test('first build only publishes Production, subsequent builds only publish Preview', async () => {
  const { makers, uploads, creations } = workspace({ existing: false })
  await deployDocs(makers, { ...options, area: 'overseas' })
  assert.deepEqual(creations, [{ name: options.name, area: 'overseas', provider: 'Upload' }])
  assert.deepEqual(uploads, [{
    projectId: project.projectId, env: 'Production', artifact: { directory: options.directory }, wait: false
  }])
  await deployDocs(makers, options)
  await deployDocs(makers, options)
  assert.deepEqual(uploads.map(it => it.env), ['Production', 'Preview', 'Preview'])
  assert.equal(creations.length, 1)
})

function clock() {
  const delays = [], warnings = []
  return { delays, warnings, sleep: ms => delays.push(ms), warn: msg => warnings.push(msg) }
}

const timeout522 = () => Object.assign(new Error('sensitive-response'), { httpStatus: 522 })

test('522 on project lookup and upload credentials retries without changing the target', async () => {
  const history = [{ deploymentId: 'live', env: 'Production', status: 'Success' }]
  const { makers, uploads, creations } = workspace({ history })
  const timing = clock()
  const { list } = makers.projects
  const { deploy } = makers.deployments
  let queries = 0, attempts = 0
  makers.projects.list = async input => {
    if (++queries < 3) throw timeout522()
    return list(input)
  }
  makers.deployments.deploy = async input => {
    if (++attempts < 2) throw timeout522()
    return deploy(input)
  }
  assert.equal((await deployDocs(makers, options, timing)).env, 'Preview')
  assert.deepEqual(timing.delays, [10000, 30000, 10000])
  assert.ok(timing.warnings.every(msg => msg.includes('HTTP 522') && !msg.includes('sensitive-response')))
  assert.equal(uploads.length, 1)
  assert.equal(creations.length, 0)
})

test('a lost project creation response is reconciled by name', async () => {
  const { makers, creations, uploads } = workspace({ existing: false })
  const { create } = makers.projects
  makers.projects.create = async input => { await create(input); throw timeout522() }
  await deployDocs(makers, options, clock())
  assert.equal(creations.length, 1)
  assert.deepEqual(uploads.map(it => it.env), ['Production'])
})

test('a lost deployment response never replays over an accepted deployment', async () => {
  const { makers, uploads } = workspace()
  const { deploy } = makers.deployments
  makers.deployments.deploy = async input => { await deploy(input); throw timeout522() }
  await assert.rejects(deployDocs(makers, options, clock()), /history changed/)
  assert.equal(uploads.length, 1)
})

test('retry after a 522 at deployment creation rechecks history before another upload', async () => {
  const { makers, uploads } = workspace({ history: [{ deploymentId: 'previous', env: 'Preview' }] })
  const { deploy, listAll } = makers.deployments
  let first = true, reads = 0
  makers.deployments.listAll = input => { reads++; return listAll(input) }
  makers.deployments.deploy = async input => {
    if (first) {
      first = false
      input.onUploadProgress()
      throw timeout522()
    }
    assert.equal(reads, 2)
    return deploy(input)
  }
  await deployDocs(makers, options, clock())
  assert.deepEqual(uploads.map(it => it.env), ['Preview'])
})

test('transient polling failures reuse the deployment ID without uploading again', async () => {
  const { makers, uploads, waits } = workspace()
  const { wait } = makers.deployments
  const timing = clock()
  makers.deployments.wait = async input => {
    const result = await wait(input)
    if (waits.length === 1) throw Object.assign(new Error(), { cause: { type: 'network-error' } })
    if (waits.length === 2) throw Object.assign(new Error(), { httpStatus: 429 })
    return result
  }
  await deployDocs(makers, options, timing)
  assert.deepEqual(waits, ['1', '1', '1'])
  assert.equal(uploads.length, 1)
  assert.deepEqual(timing.delays, [10000, 30000])
})

test('retries are bounded and permanent API errors fail immediately', async () => {
  for (const [error, expected] of [
    [timeout522(), [10000, 30000, 60000, 120000]],
    [Object.assign(new Error(), { httpStatus: 200, code: '109' }), []],
    [Object.assign(new Error(), { httpStatus: 403 }), []]
  ]) {
    const { makers, uploads } = workspace()
    const timing = clock()
    makers.deployments.deploy = async input => { uploads.push(input); throw error }
    await assert.rejects(deployDocs(makers, options, timing), err => err === error)
    assert.deepEqual(timing.delays, expected)
    assert.equal(uploads.length, expected.length + 1)
  }
})

test('empty projects and failed first deployments can still go live', async () => {
  for (const history of [[], [{ env: 'Production', status: 'Failed' }]]) {
    const { makers, uploads } = workspace({ history })
    await deployDocs(makers, options)
    assert.deepEqual(uploads.map(it => it.env), ['Production'])
  }
})

test('a failed preview never falls back to production', async () => {
  const history = [{ env: 'Production', status: 'Success' }, { env: 'Preview', status: 'Failed' }]
  const { makers, uploads } = workspace({ history, status: 'Failed' })
  await assert.rejects(deployDocs(makers, options), /Preview.*Failed/)
  assert.deepEqual(uploads.map(it => it.env), ['Preview'])
})

test('lookup errors, ambiguous records and in-flight production builds prevent uploads', async () => {
  for (const mutate of [
    makers => { makers.projects.list = async () => { throw new Error('Unauthorized') } },
    makers => { makers.projects.list = async () => ({ items: [project], total: 2 }) },
    makers => { makers.projects.list = async () => ({ items: [{ ...project, provider: 'Github' }], total: 1 }) },
    makers => { makers.deployments.listAll = async function* () { throw new Error('Offline') } },
    makers => { makers.deployments.listAll = () => [{ env: 'Production', status: 'Running' }] },
    makers => { makers.deployments.listAll = () => [{ env: null, status: 'Success' }] }
  ]) {
    const { makers, uploads, creations } = workspace()
    mutate(makers)
    await assert.rejects(deployDocs(makers, options))
    assert.deepEqual(uploads, [])
    assert.deepEqual(creations, [])
  }
})
