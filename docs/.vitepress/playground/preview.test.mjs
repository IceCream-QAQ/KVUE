import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { h } from 'vue'
import * as ep from 'element-plus'
import { renderToString } from 'vue/server-renderer'
import { example, playgroundHost } from '../../examples/build/compileSync/js/main/productionExecutable/kotlin/KVUE-docs-examples.mjs'
import { createSession } from './incremental.mjs'
import { catalog, names } from './layout.mjs'
import { kotlinSource } from './kotlin.mjs'

const source = name => readFileSync(new URL('../../examples/src/jsMain/kotlin/'+name+'.kt',import.meta.url),'utf8').trim()
const render = plan => renderToString(h(playgroundHost(),{ program:plan.program }))
const counter = source('Counter')
const body = (code, content) => code.slice(0,code.indexOf('RenderFun {'))+'RenderFun {\n'+content+'\n}\n}'

for (const name of names.filter(name=>name!=='ElementDemo')) {
  test(name + ' renders through KVUE like its Gradle-compiled counterpart', async () => {
    const compile=createSession()
    assert.equal(await render(compile(source(name),ep)),await renderToString(h(example(name))))
  })
}

test('KVUI text overloads use text children and never leak content into DOM properties',async()=>{
  const compile=createSession()
  for (const name of ['div','p','span','h1','h6','strong','button','a','label','li','td','th','option','summary']) {
    assert.equal(catalog[name].textContent,true,name)
  }
  for (const [name,spec] of Object.entries(catalog)) {
    if (!spec.textContent) continue
    const tag=name==='var'?'`var`':name
    const result=compile(tag+'("first", id = "msg")\n'+tag+'(content = "")').program.render()
    assert.equal(result[0].type,name)
    assert.equal(result[0].props.id,'msg')
    assert.equal(Object.hasOwn(result[0].props,'content'),false)
    assert.deepEqual(result[0].slots.default(),['first'])
    assert.deepEqual(result[1].slots.default(),[''])
  }
  const src=`div(id = "root") {
    label("Name", htmlFor = "name")
    span(className = "label", content = "<b>hello</b>")
    p(content = { strong("nested") })
  }`
  assert.equal(await render(compile(src)),
    '<div id="root"><label for="name">Name</label><span class="label">&lt;b&gt;hello&lt;/b&gt;</span><p><strong>nested</strong></p></div>')
  assert.ok(kotlinSource(src).code.includes(src))
  for (const tag of ['input','textarea','select','img','br','ul','ElButton']) {
    assert.ok(!catalog[tag].textContent,tag)
    assert.throws(()=>compile(tag+'("hello")'))
  }
  for (const invalid of ['div(2)','p("x") { text("y") }','p("x", content = "y")',
    'span(content = "x", content = "y")','p("x", "id")','img(content = "x")',
    'textarea { text("x") }','input(content = { text("x") })']) {
    assert.throws(()=>compile(invalid),/第 1 行/,invalid)
  }
})

test('switching between a String and nested children preserves reactive state',async()=>{
  const compile=createSession()
  const plan=compile(counter)
  plan.program.render()[2].props.onClick()
  const changed=compile(body(counter,'p(content = "count $count")'))
  assert.equal(changed.reuse,true)
  assert.equal(await render(changed),'<p>count 1</p>')
  const nested=compile(body(counter,'p { strong(count.toString()) }'))
  assert.equal(nested.env,plan.env)
  assert.equal(await render(nested),'<p><strong>1</strong></p>')
  const greeting=compile(source('Greeting'))
  greeting.program.render()[0].props['onUpdate:modelValue']('KVUI')
  assert.match(await render(greeting),/<span>你好，KVUI！<\/span>/)
})

test('adding, nesting, reordering, and dropping nodes reuses the live state',async()=>{
  const compile=createSession()
  const initial=compile(counter,ep)
  initial.program.render()[2].props.onClick()
  const changed=compile(body(counter,`
    ElCard(header = "New") {
      h2 { text("current $count") }
      ElButton(type = "success", onClick = { count += 3 }) { text("+3") }
    }
    if (count > 1) strong { text("large") }
  `),ep)
  assert.equal(changed.reuse,true)
  assert.equal(changed.env,initial.env)
  const html=await render(changed)
  assert.match(html,/<h2>current 1<\/h2>/)
  assert.match(html,/el-button--success/)
  changed.program.render()[0].slots.default()[1].props.onClick()
  assert.match(await render(changed),/<strong>large<\/strong>/)
  const simpler=compile(body(counter,'span { text("value $count") }'))
  assert.match(await render(simpler),/<span>value 4<\/span>/)
  assert.equal(simpler.reuse,true)
  assert.equal(compile(counter,ep,true).env.get('count').value,0)
})

test('new class, state, helper, computed, and alternate tree have no dependency on a starter',async()=>{
  const compile=createSession()
  const code=`@VueComponent
    class Basket : Component() {
      private var amount by ref(7)
      private val sum by computed { amount * 9 + 2 }
      private fun add(n: Int) { amount += n }
      override val body = RenderFun {
        val total = "¥$sum"
        button(onClick = { add(4) }) { text("more") }
        if (amount <= 8) p { text(total) } else h3 { text(total) }
      }
    }`
  const plan=compile(code)
  assert.match(await render(plan),/<p>¥65<\/p>/)
  plan.program.render()[0].props.onClick()
  assert.match(await render(plan),/<h3>¥101<\/h3>/)
  const other=compile(code.replaceAll('amount','items').replace('ref(7)','ref(10)'))
  assert.equal(other.reuse,false)
  assert.match(await render(other),/<h3>¥92<\/h3>/)
})

test('bare RenderFun and raw DSL compile multiple roots and nested loops',async()=>{
  const compile=createSession()
  const plan=compile(`RenderFun {
    h1 { text("Menu") }
    ul { for (n in 1..3) li(key = n) { text("item $n") } }
    repeat(2) { i -> p { text("index $i") } }
  }`)
  assert.match(await render(plan),/<li>item 1<\/li><li>item 2<\/li><li>item 3<\/li>/)
  assert.match(await render(plan),/<p>index 0<\/p><p>index 1<\/p>/)
  assert.equal(await render(compile('div { strong { text("from scratch") } }')), '<div><strong>from scratch</strong></div>')
})

test('real Element Plus components and named slots work in an existing file',async()=>{
  const compile=createSession()
  const epPlan=compile(source('ElementDemo'),ep)
  assert.match(await render(epPlan),/el-card/)
  assert.match(await render(epPlan),/el-input/)
  epPlan.program.render()[0].slots.default()[0].props['onUpdate:modelValue']('新名字')
  assert.match(await render(epPlan),/你好，新名字！/)
  const changed=compile(body(source('ElementDemo'),`ElCard {
    slot("header") { strong { text("header") } }
    ElTag(type = "success") { text(name) }
  }`),ep)
  const html=await render(changed)
  assert.match(html,/<strong>header<\/strong>/)
  assert.match(html,/el-tag--success/)
  assert.match(html,/新名字/)
  assert.equal(changed.reuse,true)
})

test('the shipped Element Plus switch writes JS truthiness to its Boolean model', async()=>{
  for (const spec of Object.values(catalog)) {
    if (spec.component) assert.ok(ep[spec.component],spec.component)
  }
  const compile=createSession()
  const plan=compile(source('ElementDemo'),ep)
  const content=()=>plan.program.render()[0].slots.default()
  const control=content().find(node=>node.type===ep.ElSwitch)
  assert.equal(control.props.modelValue,true)
  const update=control.props['onUpdate:modelValue']
  for (const value of [false, true, 0, 1, -1, 0n, NaN, '0', 'false', '', {}, [], null, undefined]) {
    update(value)
    assert.equal(plan.env.get('enabled').value,Boolean(value))
  }
  assert.equal(content().find(node=>node.type===ep.ElSwitch).props.modelValue,false)
  assert.doesNotMatch(await render(plan),/你好，/)
  update(true)
  assert.match(await render(plan),/你好，KVUE！/)
  const prepared=kotlinSource(source('ElementDemo').split('@VueComponent').at(-1)).code
  assert.match(prepared,/ElSwitch\(modelValue = enabled, onUpdateModelValue = \{ enabled = bindingBooleanValue\(it\) \}\)/)
  assert.doesNotMatch(prepared,/enabled = it\.unsafeCast/)
})

test('explicit model callbacks receive the unconverted payload',()=>{
  const manual=source('ElementDemo').replace('vModel = enabled',
    'modelValue = enabled, onUpdateModelValue = { if (it is Boolean) enabled = it }')
  const plan=createSession()(manual,ep)
  const update=plan.program.render()[0].slots.default().find(node=>node.type===ep.ElSwitch).props['onUpdate:modelValue']
  update(0)
  assert.equal(plan.env.get('enabled').value,true)
  update(false)
  assert.equal(plan.env.get('enabled').value,false)
  assert.doesNotMatch(kotlinSource(manual).code,/bindingBooleanValue/)
})

test('changes to a filtered list and string interpolation update via vModel',async()=>{
  const compile=createSession()
  const code=source('FilterList').replace('"Kotlin", "Vue", "KVUE", "KVUI"', '"ab", "A", "b"').replace('li(topic,','li(topic.uppercase(),')
  const plan=compile(code)
  plan.program.render()[0].props['onUpdate:modelValue']('a')
  assert.match(await render(plan),/<li>AB<\/li><li>A<\/li>/)
  assert.match(await render(compile(code.replace('true','false').replace('ref("")','ref("a")'))), /<li>AB<\/li><\/ul>/)
})

test('invalid edits leave the last good scope and diagnostics intact', async()=>{
  const compile=createSession()
  const older=compile(counter)
  older.program.render()[2].props.onClick()
  for (const stmt of ['div { span { text("bad") }','button(onClick = { missing++ }) {}','input(vModel = unknown)','span { text("bad) }']) {
    assert.throws(()=>compile(body(counter,stmt)),/第 .* 行/)
  }
  assert.match(await render(compile(body(counter,'p { text("actual $count") }'))), /actual 1/)
  assert.throws(()=>compile('repeat(10000) { p { text("a") } }'),/500/)
  const x=compile('p { text("<script>alert(1)</script>") }')
  assert.match(await render(x),/&lt;script&gt;/)
  assert.equal(compile.diagnose('div { p { text("new") } }'),null)
})

test('K2 uses the precompiled library and accepts a custom main verbatim',()=>{
  const src=source('ElementDemo').slice(source('ElementDemo').indexOf('@VueComponent'))
  const k=kotlinSource(src).code
  assert.match(k,/import demo\.elementplus\.\*/)
  assert.match(k,/ElInput\(modelValue = provided\(name\), onUpdateModelValue/)
  assert.match(k,/factory = \{ ElementDemo\(\) \}/)
  assert.match(kotlinSource('RenderFun { div {} }').code,/class PlaygroundRoot/)
  const custom='fun main() { println(42) }'
  assert.equal(kotlinSource(custom).code,custom)
  assert.ok(Object.keys(catalog).filter(x=>x.startsWith('El')).length>100)
  assert.ok(Object.keys(catalog).filter(x=>catalog[x].tag).length>90)
  assert.equal(createSession().diagnose(src.replace('text("重置")','text(name.chunked(2).joinToString())')).k2,true)
})
