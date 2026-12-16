import { setTimeout as delay } from 'node:timers/promises'

const failed = new Set(['Failed', 'Timeout', 'Cancelled', 'Invalid'])
const backoff = [10, 30, 60, 120]

function transient(error) {
  const status = error.httpStatus
  return status === 408 || status === 429 || (status >= 500 && status < 600) ||
    error.name === 'RateLimitError' || error.name === 'TimeoutError' ||
    error.cause?.type === 'network-error'
}

async function retry(stage, operation, { sleep = delay, warn = console.warn } = {}) {
  for (let attempt = 0; ; attempt++) {
    try {
      return await operation()
    } catch (error) {
      if (attempt >= backoff.length || !transient(error)) throw error
      const seconds = backoff[attempt]
      const reason = error.httpStatus ? `HTTP ${error.httpStatus}` : 'network or rate limit'
      warn(`EdgeOne china · ${stage} · ${reason} · retry ${attempt + 1}/${backoff.length} in ${seconds}s`)
      await sleep(seconds * 1000)
    }
  }
}

async function findOrCreate(makers, name, area) {
  // Always look up the project again if a create response was lost.
  const { items, total } = await makers.projects.list({ name })
  if (total === 0 && items.length === 0) {
    const { projectId } = await makers.projects.create({ name, provider: 'Upload', area })
    if (!projectId) throw new Error('Missing EdgeOne project ID')
    return projectId
  }

  const project = items[0]
  if (total !== 1 || items.length !== 1 || project.name !== name || !project.projectId) {
    throw new Error('Expected exactly one matching EdgeOne project')
  }
  if (project.provider && project.provider !== 'Upload') {
    throw new Error('EdgeOne requires a direct-upload project for this workflow')
  }
  return project.projectId
}

async function target(makers, projectId) {
  // Consult the project's history, independent of Actions run numbers and caches.
  // Never turn an API error or an unfinished deployment into a production write.
  let latestId = null
  for await (const record of makers.deployments.listAll({
    projectId, order: { field: 'createdOn', direction: 'desc' }
  })) {
    latestId ??= record.deploymentId ?? ''
    if (record.usedInProd || record.env === 'Preview' ||
        (record.env === 'Production' && record.status === 'Success')) {
      return { env: 'Preview', latestId }
    }
    if (record.env !== 'Production' || !failed.has(record.status)) {
      throw new Error('Check the unresolved deployment in EdgeOne before retrying')
    }
  }
  // An empty project or a failed first upload still needs its first live version.
  return { env: 'Production', latestId }
}

export async function deployDocs(makers, { name, area, directory }, timing) {
  if (!name?.trim()) throw new Error('Missing EDGEONE_PROJECT_NAME')
  const projectId = await retry('project lookup', () => findOrCreate(makers, name.trim(), area), timing)
  const { env, latestId } = await retry('deployment history', () => target(makers, projectId), timing)

  let uploaded = false
  const { deploymentId } = await retry(`${env} upload`, async () => {
    // The SDK reports upload completion just before CreatePagesDeployment.
    // If that response was lost, never replay over a new or unknown deployment.
    if (uploaded) {
      const current = await target(makers, projectId)
      if (latestId === '' || current.latestId !== latestId || current.env !== env) {
        throw new Error('EdgeOne deployment history changed after upload. Check the console before retrying.')
      }
    }
    uploaded = false
    return makers.deployments.deploy({
      projectId, env, artifact: { directory }, wait: false,
      onUploadProgress() { uploaded = true }
    })
  }, timing)
  if (!deploymentId) throw new Error('Missing EdgeOne deployment ID. Check the console before retrying.')

  // Polling failures must never trigger another upload or restart the 15-minute timeout.
  const deadline = Date.now() + 15 * 60_000
  const result = await retry(`${env} status`, () => {
    const timeout = Math.floor((deadline - Date.now()) / 1000)
    if (timeout <= 0) throw new Error(`Timed out waiting for EdgeOne deployment ${deploymentId}`)
    return makers.deployments.wait({ projectId, deploymentId, timeout })
  }, timing)
  // The SDK also resolves its promise for terminal failure states.
  if (result.status !== 'Success') {
    throw new Error(`EdgeOne ${env} deployment ${result.deploymentId} ended with ${result.status}`)
  }
  return { env, deploymentId: result.deploymentId, previewUrl: result.previewUrl }
}
