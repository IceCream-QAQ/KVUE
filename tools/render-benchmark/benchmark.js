import { createApp, nextTick, shallowReactive, version } from 'vue'
import Template from './OrdersTable.vue'
import JSX from './OrdersTable.jsx'
import { ordersTable } from './build/compileSync/js/main/productionExecutable/kotlin/KVUE-render-benchmark.mjs'

const components = { Template, JSX, KVUE: ordersTable() }
const host = document.querySelector('#app')

function dataset(size) {
  const rows = Array.from({ length: size }, (_, i) => ({
    id: String(10000 + i),
    product: `Product ${i % 37}`,
    price: `$${100 + i % 80}.00`,
    status: i % 3 ? 'Shipped' : 'Pending',
  }))
  const updated = rows.map((row, i) => i % 10 ? row : { ...row, price: '$199.00' })
  return { rows, updated, reversed: updated.slice().reverse() }
}

function checkDOM(model, nodes, stage) {
  const rows = host.querySelectorAll('table > tbody > tr')
  if (rows.length !== model.rows.length) throw new Error(`${stage}: wrong row count`)
  for (const [i, row] of rows.entries()) {
    const { id, product, price, status } = model.rows[i]
    const expected = [id, product, price, status]
    if (row.cells.length !== expected.length ||
        expected.some((text, j) => row.cells[j].textContent !== text) ||
        row.className !== (model.selectedId === id ? 'selected' : '')) {
      throw new Error(`${stage}: incorrect row at index ${i}`)
    }
    if (stage === 'mount') nodes.set(id, row)
    else if (nodes.get(id) !== row) throw new Error(`${stage}: lost identity for key ${id}`)
  }
}

// All three production components return a render function from setup().
// Instrument only the dedicated render pass, leaving DOM and layout runs intact.
function timeRender(component, record) {
  return {
    ...component,
    setup(props, context) {
      const render = component.setup(props, context)
      if (typeof render !== 'function') throw new Error('Expected setup() to return a render function')
      return function (...args) {
        const start = performance.now()
        const vnode = render.apply(this, args)
        record(performance.now() - start)
        return vnode
      }
    },
  }
}

// Keep one table mounted so the cost of a selection is independent of the other operations.
async function prepareSteady(component, rows, lastId) {
  const firstId = rows[0].id
  const model = shallowReactive({ rows, selectedId: firstId })
  const app = createApp(component, { model })
  const nodes = new Map()
  app.mount(host)
  await nextTick()
  checkDOM(model, nodes, 'mount')
  void host.offsetHeight

  async function select() {
    const next = model.selectedId === firstId ? lastId : firstId
    const start = performance.now()
    model.selectedId = next
    await nextTick()
    void host.offsetHeight
    return { select: performance.now() - start }
  }

  await select()
  checkDOM(model, nodes, 'select')
  window.sample = select
  window.finish = () => {
    checkDOM(model, nodes, 'select')
    app.unmount()
    if (host.childNodes.length) throw new Error('Unmount left stale DOM')
  }
}

window.prepare = async ({ variant, size, metric }) => {
  if (!import.meta.env.PROD || !crossOriginIsolated) throw new Error('Expected an isolated production build')
  const layout = metric === 'layout'
  const renderTimes = []
  const component = metric === 'render'
    ? timeRender(components[variant], ms => renderTimes.push(ms))
    : components[variant]
  const { rows, updated, reversed } = dataset(size)
  const selectedId = rows.at(-1).id
  if (metric === 'steady') {
    await prepareSteady(component, rows, selectedId)
    return version
  }

  async function sample(verify = false) {
    const model = shallowReactive({ rows, selectedId: rows[0].id })
    const nodes = verify && new Map()
    const times = {}
    const app = createApp(component, { model })

    async function measure(stage, change) {
      const start = performance.now()
      change()
      await nextTick()
      if (layout) void host.offsetHeight
      const elapsed = performance.now() - start
      if (metric === 'render') {
        if (renderTimes.length !== 1) throw new Error(`${stage}: expected exactly one render`)
        times[stage] = renderTimes.pop()
      } else {
        times[stage] = elapsed
      }
      if (verify) checkDOM(model, nodes, stage)
    }

    try {
      if (layout) void host.offsetHeight
      await measure('mount', () => app.mount(host))
      await measure('select', () => { model.selectedId = selectedId })
      await measure('prices', () => { model.rows = updated })
      await measure('reverse', () => { model.rows = reversed })
    } finally {
      app.unmount()
    }
    if (host.childNodes.length) throw new Error('Unmount left stale DOM')
    return times
  }

  // Check the complete sequence separately so DOM reads stay outside measured runs.
  await sample(true)
  window.sample = sample
  return version
}
