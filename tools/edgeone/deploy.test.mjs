import assert from 'node:assert/strict'
import test from 'node:test'
import { deployDocs } from './deploy.mjs'

const options = { name: 'kvue-docs', directory: 'docs/.vitepress/dist' }
const project = { name: options.name, projectId: 'test-id', provider: 'Upload' }

function workspace({ existing = true, history = [], status = 'Success' } = {}) {
  const uploads = []
  const creations = []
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
      async *listAll({ projectId }) {
        assert.equal(projectId, project.projectId)
        yield* history
      },
      async deploy(input) {
        uploads.push(input)
        const record = { env: input.env, status, deploymentId: String(uploads.length) }
        history.push(record)
        return record
      }
    }
  }
  return { makers, uploads, creations }
}

test('first build only publishes Production, subsequent builds only publish Preview', async () => {
  const { makers, uploads, creations } = workspace({ existing: false })
  await deployDocs(makers, { ...options, area: 'overseas' })
  assert.deepEqual(creations, [{ name: options.name, area: 'overseas', provider: 'Upload' }])
  assert.deepEqual(uploads, [{
    projectId: project.projectId, env: 'Production', artifact: { directory: options.directory }, wait: true
  }])
  await deployDocs(makers, options)
  await deployDocs(makers, options)
  assert.deepEqual(uploads.map(it => it.env), ['Production', 'Preview', 'Preview'])
  assert.equal(creations.length, 1)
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
