import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { edit, command, replace } from './editing.mjs'
import { createSession } from './incremental.mjs'
import { colorize, suggestions, callInfo, symbolInfo, bindingsAt } from './language.mjs'

function sample(name) {
  const source = readFileSync(new URL('../../examples/src/jsMain/kotlin/'+name+'.kt',import.meta.url),'utf8')
  const code = source.slice(source.indexOf('@VueComponent')).trim()
  return { code, session: createSession() }
}

function point(text) {
  const start = text.indexOf('|')
  return { code: text.replace('|',''), start, end:start }
}
function complete(name, target, draft, manual=false) {
  const { code, session } = sample(name)
  const state = point(code.replace(target, () => draft))
  const list = suggestions(state.code,state.start,manual)
  return {
    labels: list?.rows.map(r => r.label) ?? [],
    choose: label => session(replace(state,list.rows.find(r => r.label === label).insert,list.start,list.end).code)
  }
}
test('highlighting preserves draft offsets and distinguishes interpolation from escaped dollars', () => {
  const { code } = sample('Greeting')
  for (const draft of ['"未完成','"${name.up','"a\\','"中文 ${name.trim().uppercase()} $name \\$name"','"😀" // }']) {
    const src = code.replace('"你好，$name！"', () => draft)
    const {parts} = colorize(src)
    assert.equal(parts.map(p => p.value).join(''),src)
    for (const p of parts) assert.equal(src.slice(p.at,p.end),p.value)
    assert.equal(parts.at(-1).value,'}')
  }
  const balanced = code.replace('ref("Kotlin")','ref("{") // }')
  assert.equal(colorize(balanced).pairs.get(balanced.indexOf('{')),balanced.length-1)
  const {parts} = colorize('val name = "KVUE"\n"中文 ${name.trim()} $name \\$name"')
  assert.equal(parts.filter(p => p.kind === 'field' && p.value === 'name').length,3)
  assert(parts.some(p => p.kind === 'fn' && p.value === 'trim'))
})
test('expression and template completions respect type, prefix, and existing parentheses', () => {
  const greet = draft => complete('Greeting','"你好，$name！"',draft)
  const call = greet('name.up|percase()')
  assert.deepEqual(call.labels,['uppercase()'])
  const upper=call.choose('uppercase()')
  upper.env.get('name').value='kvue'
  assert.equal(upper.program.render()[1].slots.default()[0],'KVUE')
  const interpolation = greet('"你好 ${name.|uppercase()}"')
  assert.equal(interpolation.choose('length').program.render()[1].slots.default()[0],'你好 6')
  assert.equal(greet('name.trim().lo|').choose('lowercase()').program.render()[1].slots.default()[0],'kotlin')
  assert.deepEqual(greet('"$na|！"').labels,['name'])
  assert.deepEqual(greet('"ordinary na|"').labels,[])
  assert.deepEqual(greet('unknown.|').labels,[])
  assert.deepEqual(complete('Counter','"$count"','"${count.|}"').labels,['toString()'])
  assert.deepEqual(complete('Counter','count++','count++ // co|',true).labels,[])
})
test('text-capable tags complete both overloads, then suggest only available arguments',()=>{
  const rows = s => {
    const {code,start}=point(s)
    return suggestions(code,start,true)?.rows ?? []
  }
  const content = s=>rows(s).find(r=>r.label==='content')
  assert.match(symbolInfo('button')[0],/content: String/)
  assert.match(callInfo('span(',5)[0],/content: String/)
  assert(rows('sp|').some(r=>r.insert==='span("")'))
  assert(rows('sp|').some(r=>r.insert==='span {  }'))
  assert(rows('but|').some(r=>r.insert==='button("按钮", onClick = {  })'))
  assert.equal(content('p(con|)').insert,'content = ""')
  assert.equal(content('p(id = "title", co|)').result,'String')
  assert.equal(content('p("message", |)'),undefined)
  assert.equal(content('p(name.trim(), |)'),undefined)
  assert.equal(content('p(content = "message", |)'),undefined)
  assert.equal(content('div(|) { p("message") }'),undefined)
  assert.equal(content('input(|)'),undefined)
  assert(rows('textar|').some(r=>r.insert==='textarea()'))
  assert.equal(content('ElButton(|)'),undefined)
  assert(rows('val title = "OK"\nbutton(tit|)').some(r=>r.insert==='title'))
  assert.deepEqual(rows('val n = 1\nval value = "ok"\np(content = |)').map(r=>r.label),['value'])
  assert(rows('button("OK", on|)').some(r=>r.label==='onClick'))
  assert(rows('button(onClick = { log("x,y") }, |)').some(r=>r.label==='content'))
})
test('only offer snippets at writable event sites', () => {
  const count = complete('Counter','count++','cou|')
  assert(count.labels.includes('count += 1'))
  const next=count.choose('count += 1')
  next.program.render()[2].props.onClick()
  assert.equal(next.env.get('count').value,1)
  assert.deepEqual(complete('Counter','count++','co|++').labels,['count'])
  assert.deepEqual(complete('Counter','count++','count += co|').labels,['count'])
  assert(complete('Counter','button','but|',true).labels.includes('button'))
  assert.deepEqual(complete('Cart','quantity * 12','qu|').labels,['quantity'])
  assert(complete('FilterList','li(topic,','li(to|,').labels.includes('topic'))
  assert.deepEqual(complete('FilterList','true','fa|').labels,['false'])
})
test('typing and error inspection never commit an in-progress preview', () => {
  const { session, code } = sample('Greeting')
  session(code)
  const good = code.replace('Kotlin','😀')
  assert.equal(session.diagnose(good),null)
  const bad = good.replace('$name','${name.bad()}')
  const err = session.diagnose(bad)
  assert.equal(bad.slice(err.offset,err.offset+err.length),'bad')
  assert.equal(err.line,7)
  assert.equal(session.diagnose(good.replace('span(','p(')),null)
  assert.equal(session(good).reuse,false)
  assert.match(callInfo('input(vModel = name, place',25)[0],/input/)
  assert.equal(symbolInfo('name',bindingsAt(code,code.indexOf('input(')))[0],'var name: String')
  assert.equal(symbolInfo('constructor',[]),null)
})
test('keymap leaves IME composition and unrelated shortcuts alone', () => {
  for (const mod of [{metaKey:true},{ctrlKey:true}]) {
    for (const [code,op] of [['Slash','comment'],['KeyD','duplicate'],['KeyZ','undo'],['KeyP','parameters']]) {
      assert.equal(command({...mod,code}),op)
      assert.equal(command({...mod,code,isComposing:true}),undefined)
    }
    assert.equal(command({...mod,key:'Enter'},true),'preview')
    assert.equal(command({...mod,code:'KeyZ',shiftKey:true}),'redo')
    assert.equal(command({...mod,code:'KeyL',altKey:true}),'format')
    assert.equal(command({...mod,code:'KeyC'}),undefined)
  }
  assert.equal(command({key:'Enter',keyCode:229},true),undefined)
  assert.equal(command({key:'Enter'},true),'accept')
  assert.equal(command({key:'Tab'},true),'accept')
  assert.equal(command({key:'Escape'},true),'dismiss')
  assert.equal(command({code:'Space',ctrlKey:true}),'complete')
  assert.equal(command({key:'F10',shiftKey:true}),'preview')
  assert.equal(command({metaKey:true,key:'Backspace'}),'deleteLine')
  assert.equal(command({ctrlKey:true,code:'KeyY'}),'deleteLine')
})
test('line operations preserve the selection and exclude an empty trailing line', () => {
  const state = {code:'  first\n  second\nlast', start:0, end:17}
  const commented = edit(state,'comment')
  assert.equal(commented.code,'  // first\n  // second\nlast')
  assert.deepEqual(edit(commented,'comment'),state)
  assert.deepEqual(edit(edit(state,'indent'),'unindent'),state)
  assert.equal(edit(point('a\nb|\nc'),'moveUp').code,'b\na\nc')
  assert.equal(edit(point('a\nb|\nc'),'moveDown').code,'a\nc\nb')
  assert.equal(edit(point('a\nb|'),'duplicate').code,'a\nb\nb')
  assert.equal(edit(point('a\nb|'),'deleteLine').code,'a')
  assert.equal(edit(point('a\n  b|c'),'newLine').code,'a\n  bc\n  ')
})
test('auto-pairs, indentation and formatting ignore braces inside text and comments', () => {
  assert.equal(edit(point('x(|)'),'erasePair').code,'x')
  assert.deepEqual(edit(point('x|'),'pair','('), point('x(|)'))
  assert.deepEqual(edit(point('x(|)'),'pair',')'), point('x()|'))
  assert.deepEqual(edit(point('  {|}'),'enter'), point('  {\n      |\n  }'))
  assert.equal(edit(point('// |'),'pair','('),undefined)
  assert.equal(edit(point('if (a) {\ntext("}") // {\n|}'),'format').code,'if (a) {\n    text("}") // {\n}')
})

test('Enter expands an empty Kotlin block and leaves the caret one level inside', () => {
  for (const gap of ['|',' | ','|  ','  |','\t | \t']) {
    assert.deepEqual(edit(point('XXX {'+gap+'}'),'enter'),point('XXX {\n    |\n}'))
  }
  assert.deepEqual(edit(point('div {\n    ElCard { | } // card\n}'),'enter'),
    point('div {\n    ElCard {\n        |\n    } // card\n}'))
  assert.deepEqual(edit(point('    button(onClick = { | })'),'enter'),
    point('    button(onClick = {\n        |\n    })'))
  assert.deepEqual(edit(point('// XXX { | }'),'enter'),point('// XXX { \n| }'))
  assert.deepEqual(edit(point('text("{ | }")'),'enter'),point('text("{ \n| }")'))
  assert.deepEqual(edit(point('div { | }'),'newLine'),point('div {  }\n|'))
})

test('completion follows newly declared variables and imported Element Plus props, events and enums',()=>{
  const A = s => {
    const state=point(s)
    return suggestions(state.code,state.start,true)?.rows ?? []
  }
  assert(A('RenderFun { ElBu| }').some(r=>r.label==='ElButton' && r.insert.includes('primary')))
  assert(A('ElCard(hea|)').some(r=>r.label==='header'))
  assert(A('ElButton(onC|)').some(r=>r.label==='onClick'))
  assert(A('ElButton(type = "pr|")').some(r=>r.label==='primary'))
  assert(A('var note by ref("")\nElInput(vModel = no|)').some(r=>r.label==='note'))
  assert(A('var clicks by ref(1)\nbutton(onClick = { cli| })').some(r=>r.label==='clicks++'))
})
