import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createLiveDiagnostics, kvueIssues } from './diagnostics.mjs'
import { suggestions } from './language.mjs'
import { names } from './layout.mjs'
import { kotlinSource } from './kotlin.mjs'

const check = createLiveDiagnostics()
const sample = name => readFileSync(new URL('../../examples/src/jsMain/kotlin/'+name+'.kt',import.meta.url),'utf8').trim()
const modes = ['js','k2']
const codes = source => kvueIssues(source).map(e=>e.code)

test('both modes use the precompiled rules on unmodified Kotlin, before vModel expansion',()=>{
  for(const [source,expected,selected] of [
    ['ElButton(type = "typo")','JS_DOMAIN','"typo"'],
    ['ElInput(modelValue = false)','JS_DOMAIN','false'],
    ['val a = "😀"\nElInput(vModel = a)','BINDING_READ_ONLY','a'],
    ['var a = "x"\nElInput(vModel = a, modelValue = "y")','BINDING_CONFLICT','a'],
    ['var state by ref("on")\nElSwitch(vModel = state)','BINDING_EVENT','state'],
    ['val enabled by ref(true)\nElSwitch(vModel = enabled)','BINDING_READ_ONLY','enabled'],
    ['var enabled by ref(true)\nElInput(vModel = enabled)','JS_DOMAIN','enabled'],
    ['ElInput(vModel = "literal")','BINDING_TARGET','"literal"'],
    ['ElCard { if(true) slot("header") { text("bad") } }','SLOT_PLACEMENT','slot'],
    ['ElCard { val a = "x"; slot("header") { text(a) } }','SLOT_CAPTURE','slot'],
    ['class Demo : Component() { @Prop val title by property<String>() }','OPTIONAL_PROP_DEFAULT','property'],
    ['class Demo : Component() { @Prop var title by property("x") }','PROP_DELEGATE','title']
  ]) {
    for(const mode of modes) {
      const [issue] = check(source,mode)
      assert.equal(issue?.code,expected,source)
      assert.equal(issue.severity,'ERROR')
      assert.equal(source.slice(issue.offset,issue.offset+issue.length),selected)
      assert.equal(issue.line,source.slice(0,issue.offset).split('\n').length)
    }
  }
  const alias='var a = "x"\nElInput(vModel = a, bindModelValue = a)'
  assert.deepEqual(codes(alias),['BINDING_ALIAS','BINDING_ALIAS'])
  assert.deepEqual(check(alias,'k2').map(i=>i.offset),[alias.indexOf('a,'),alias.lastIndexOf('a)')])
  assert.ok(!kotlinSource(alias).code.includes('vModel = a'))
})

test('named arguments, literals and scopes survive comments and nested callbacks',()=>{
  const source='// ElButton(type="bad")\nval a = "😀"; ElButton(onClick = { println("a,b") }, type = "bad")\nElInput(vModel = a)'
  const issues=check(source,'k2')
  assert.deepEqual(issues.map(i=>i.code),['JS_DOMAIN','BINDING_READ_ONLY'])
  assert.equal(issues[0].offset,source.indexOf('"bad")\nElInput'))
  assert.equal(issues[1].offset,source.lastIndexOf('a)'))
  assert.deepEqual(codes('val a = "x"; div { var a = "y"; ElInput(vModel=a) }; ElInput(vModel=a)'),['BINDING_READ_ONLY'])
  assert.deepEqual(codes('ElButton(type = if (ok) "primary" else "typo")'),['JS_DOMAIN'])
  assert.deepEqual(codes('ElInput(modelValue = provided(false))'),['JS_DOMAIN'])
})

test('domain facts follow immutable aliases at declaration time and check every branch',()=>{
  const call='ElButton(type = choice)'
  const prefix='var ok by ref(false)\nval primary = "primary"\n'
  for(const mode of modes) {
    const valid=prefix+'val choice = if (ok) primary else "success"\n'+call
    assert.deepEqual(check(valid,mode),[])
    const invalid=valid.replace('"success"','"typo"')
    assert.deepEqual(check(invalid,mode).map(i=>[i.code,i.offset]),[['JS_DOMAIN',invalid.lastIndexOf('choice')]])
  }
  for(const value of ['primary','provided(primary)','when { ok -> primary; else -> "success" }']) {
    assert.deepEqual(codes(prefix+'val choice = '+value+'\ndiv { val primary = "bad"; '+call+' }'),[])
  }
  assert.deepEqual(codes('val choice: String? = null\n'+call),[])
  assert.deepEqual(codes('val choice: String? = if (ok) null else "typo"\n'+call),['JS_DOMAIN'])
  for(const value of ['when (ok) { true -> "bad"\nelse -> primary }','if (ok) "primary" else "bad"']) {
    assert.deepEqual(codes(prefix+'val choice: String = '+value+'\n'+call),['JS_DOMAIN'])
  }
  for(const decl of ['var choice = "primary"','val choice by ref("primary")','val choice: String = resolve()']) {
    assert.deepEqual(codes(decl+'\n'+call),['JS_DOMAIN'])
  }
  assert.deepEqual(codes('val choice = "bad" + suffix\n'+call),[])
})

test('unknown types, incomplete drafts and other Kotlin calls do not block K2',()=>{
  for(const source of [
    'fun main() { println("ElSwitch(vModel = flag)") }',
    'fun ElButton(type: String) {}\nfun main() { ElButton(type="custom") }',
    'fun main() { ElButton(type = resolveType()) }',
    'var a by ref(false); input(vModel = a)',
    'class Demo : Component() { @Prop(required = true) val title by property<String>() }',
    'ElInput(vModel = viewModel.field)', 'ElInput(vModel = unfinished', 'ElInput(vModel = )',
    'ElButton(type = "bad', 'ElButton(type = "primary")', '/* ElInput(vModel = false) */',
    'ElCard { slot("header") { val x="ok"; text(x) } }'
  ]) assert.deepEqual(check(source,'k2'),[],source)
  const full='fun main() { println("x") }'
  assert.equal(check(full,'js')[0].k2,true)
  assert.deepEqual(check(full,'k2'),[])
  assert.deepEqual(check('fun render() { ElTag(type="typo") }','k2').map(e=>e.code),['JS_DOMAIN'])
})

test('shipped examples and switch completion stay valid in both modes',()=>{
  for(const name of names) for(const mode of modes) {
    const file=sample(name)
    assert.deepEqual(check(file.slice(file.indexOf('@VueComponent')),mode),[],name)
  }
  for(const declaration of ['var enabled by ref(true)', 'var enabled by ref<Boolean>(false)', 'var enabled: Boolean = true']) {
    const source=declaration+'\nElSw'
    const row=suggestions(source,source.length).rows.find(row=>row.label==='ElSwitch')
    assert.equal(row.insert,'ElSwitch(vModel = enabled)')
    const inserted=source.slice(0,-4)+row.insert
    for(const mode of modes) assert.deepEqual(check(inserted,mode),[])
    assert.match(kotlinSource(inserted).code,/enabled = bindingBooleanValue\(it\)/)
  }
  assert.deepEqual(codes('var flag: Boolean? = null\nElSwitch(vModel = flag)'),['BINDING_EVENT'])
  assert.deepEqual(codes('var flag by ref(true)\nElSwitch(vModel = flag, onUpdateModelValue = {})'),['BINDING_CONFLICT'])
  assert.match(kotlinSource('var it by ref(true)\nElSwitch(bindModelValue = it)').code,
    /onUpdateModelValue = \{ value -> it = bindingBooleanValue\(value\) \}/)
})

test('native text and block conflicts are reported before either compiler runs',()=>{
  for(const mode of modes) {
    for(const source of ['p("hello") { text("again") }','button(content = "ok", onClick = {}) {}',
      'div("text", content = "again")','val name = "x"\nspan(name) {}']) {
      const [error]=check(source,mode)
      assert.match(error.message,/content/,source)
      assert.ok(['{','content'].includes(source.slice(error.offset,error.offset+error.length)))
    }
    assert.deepEqual(check('div(id = "root") { span(content = "ok") }',mode),[])
  }
  assert.deepEqual(check('div(mapOf("title" to "a")) { p("ok") }','k2'),[])
  assert.deepEqual(check('fun p(s: String, block: () -> Unit) {}\np("ok") {}','k2'),[])
})

test('required props and typed branches use catalog facts without guessing positional arguments',()=>{
  assert.deepEqual(codes('ElOption(label = "Missing value")'),['REQUIRED_PROP'])
  assert.deepEqual(codes('ElOption(value = 3)'),[])
  assert.deepEqual(codes('ElOption(3)'),[])
  assert.deepEqual(codes('ElButton(type = if (ok) { "primary" } else { "typo" })'),['JS_DOMAIN'])
  assert.deepEqual(codes('val x = "ok"\nfun test(x: Boolean) { ElInput(modelValue = x) }'),['JS_DOMAIN'])
  assert.deepEqual(codes('val x = true\nfun test(x: String) { ElInput(modelValue = x) }'),[])
})

test('raw string contents stay opaque, interpolated slot locals are captures',()=>{
  const source='val demo = """\nElSwitch(vModel = true)\n"""\nElTag(type = "bad")'
  const [issue]=check(source,'k2')
  assert.deepEqual(codes(source),['JS_DOMAIN'])
  assert.equal(issue.offset,source.indexOf('"bad"'))
  assert.deepEqual(codes('ElCard { val label = "title"; slot("header") { text("$label") } }'),['SLOT_CAPTURE'])
  assert.deepEqual(codes('ElCard { val label = "title"; slot("header") { val label = "inner"; text(label) } }'),[])
})
