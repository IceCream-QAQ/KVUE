const failed = new Set(['Failed', 'Timeout', 'Cancelled', 'Invalid'])

async function target(makers, name, area) {
  const { items, total } = await makers.projects.list({ name })
  if (total === 0 && items.length === 0) {
    const { projectId } = await makers.projects.create({ name, provider: 'Upload', area })
    return { projectId, env: 'Production' }
  }

  const project = items[0]
  if (total !== 1 || items.length !== 1 || project.name !== name || !project.projectId) {
    throw new Error('Expected exactly one matching EdgeOne project')
  }
  if (project.provider && project.provider !== 'Upload') {
    throw new Error('EdgeOne requires a direct-upload project for this workflow')
  }

  // Consult the project's history, independent of Actions run numbers and caches.
  // Never turn an API error or an unfinished deployment into a production write.
  const { projectId } = project
  for await (const record of makers.deployments.listAll({
    projectId, order: { field: 'createdOn', direction: 'asc' }
  })) {
    if (record.usedInProd || record.env === 'Preview' ||
        (record.env === 'Production' && record.status === 'Success')) {
      return { projectId, env: 'Preview' }
    }
    if (record.env !== 'Production' || !failed.has(record.status)) {
      throw new Error('Check the unresolved deployment in EdgeOne before retrying')
    }
  }
  // An empty project or a failed first upload still needs its first live version.
  return { projectId, env: 'Production' }
}

export async function deployDocs(makers, { name, area, directory }) {
  if (!name?.trim()) throw new Error('Missing EDGEONE_PROJECT_NAME')
  const { projectId, env } = await target(makers, name.trim(), area)
  const result = await makers.deployments.deploy({
    projectId, env, artifact: { directory }, wait: true
  })
  // The SDK also resolves its promise for terminal failure states.
  if (result.status !== 'Success') {
    throw new Error(`EdgeOne ${env} deployment ${result.deploymentId} ended with ${result.status}`)
  }
  return { env, deploymentId: result.deploymentId, previewUrl: result.previewUrl }
}
