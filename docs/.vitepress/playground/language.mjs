import { labels, members, tokenize } from './expression.mjs'

import { catalog, infoFor, aliases } from './layout.mjs'

const keywords = new Set('by class val var private public internal protected override fun return if else when for in is as true false null object import package this'.split(' '))
const tags = new Set([...Object.keys(catalog),'text','slot'])
const help = {
  VueComponent: ['@VueComponent', '声明 KVUE 组件。项目构建时由 KSP 生成组件定义和渲染接口。'],
  Component: ['Component()', '组件基类，每次预览会创建新的实例。'],
  RenderFun: ['RenderFun { … }', '描述界面，读取的响应式值变化时会重新渲染。'],
  ref: ['ref(initial: T)', '创建响应式状态，可以修改初始值。'],
  computed: ['computed { expression }', '根据依赖计算只读值，依赖变化时更新。'],
  vModel: ['vModel = variable', '绑定到可写变量。非空 Boolean 目标按 JavaScript 的 Boolean(value) 规则写回。'],
  onClick: ['onClick = { … }', '点击时更新状态，例如 count += 2。'],
  input: ['input(vModel, placeholder)', '输入框的内容会写回绑定的状态。'],
  text: ['text(value: String)', '显示文字，支持字符串模板。'],
  listOf: ['listOf(vararg items: String)', '创建列表，可在 for 或 filter 中使用。'],
  disabled: ['disabled: Boolean', '为 true 时禁用按钮。'],
  placeholder: ['placeholder: String', '输入框为空时显示的提示。'],
  ignoreCase: ['ignoreCase: Boolean', '为 true 时忽略大小写。'],
  contains: ['contains(query: String, ignoreCase: Boolean)', '检查是否包含搜索内容。']
}
const descriptions = {
  uppercase: '转换为大写', lowercase: '转换为小写', reversed: '反转字符顺序',
  trim: '去掉两端的空白', length: '字符串长度', toString: '转换为字符串'
}

export function symbolInfo(word, bindings = []) {
  const arg = bindings.find(arg => arg.name === word)
  if (arg) return [`${arg.mutable ? 'var' : 'val'} ${word}: ${labels[arg.type]}`, arg.mutable ? '可写状态' : '只读值']
  if (members.has(word)) {
    const item = members.get(word)
    return [item.label + ': ' + labels[item.type], descriptions[word]]
  }
  if (Object.hasOwn(help,word)) return help[word]
  const spec=infoFor(word)
  if (!spec) return null
  if (spec.textContent) {
    const fields=word==='button'?'…, onClick = …':'…, id = …'
    return [word+'(content: String, '+fields+')  /  '+word+'(…) { … }',
      'KVUI · <'+word+'> 的首个字符串是正文。用 id = "intro" 指定 ID，嵌套内容请改用尾随代码块。']
  }
  const fields=Object.keys(spec.props).filter(k=>!['key','className','style'].includes(k)).slice(0,6)
  return [word+'('+fields.join(', ')+')',spec.component?'Element Plus · '+spec.component:'KVUI · <'+spec.tag+'>']
}

export function callInfo(source, at) {
  const tokens = tokenize(source.slice(0, at),true)
  const stack = []
  for (const [i, t] of tokens.entries()) {
    if (t.value === '(' || t.value === '{') {
      const owner = tokens[i-1]?.value
      stack.push(owner === '=' ? tokens[i-2]?.value : owner)
    }
    if (t.value === ')' || t.value === '}') stack.pop()
  }
  return symbolInfo(stack.at(-1))
}

// Preserve every code unit, including whitespace and unfinished templates, so
// selection offsets are identical in the native textarea and the colored copy.
export function colorize(code) {
  const parts = []
  const properties = new Set()
  const pairs = new Map()
  const openings = []
  const closes = { ')':'(', ']':'[', '}':'{' }
  function emit(at, value, kind = '') {
    if (!value) return
    const end = at + value.length
    parts.push({ at, end, value, kind })
    if (['(','[','{'].includes(value)) openings.push({ at, value })
    if (openings.length && Object.hasOwn(closes,value) && openings.at(-1).value === closes[value]) {
      const open = openings.pop().at
      pairs.set(open, at)
      pairs.set(at, open)
    }
  }
  function string(value, offset) {
    let pos = 0
    for (const match of value.matchAll(/\\.|\$(?:([A-Za-z_]\w*)|\{([^}"]*)(\})?)/g)) {
      if (match[0][0] === '\\') continue
      emit(offset+pos, value.slice(pos,match.index), 'str')
      const start = offset + match.index
      emit(start,'$', 'kw')
      if (match[1]) emit(start+1,match[1],'field')
      else {
        emit(start+1,'{','kw')
        scan(match[2],start+2)
        if (match[3]) emit(start+2+match[2].length,'}','kw')
      }
      pos = match.index + match[0].length
    }
    emit(offset+pos,value.slice(pos),'str')
  }
  function scan(input, offset) {
    const tokens = tokenize(input,true)
    let pos = 0
    for (const [i, {value,at}] of tokens.entries()) {
      const prev = tokens[i-1]?.value
      const next = tokens[i+1]?.value
      emit(offset+pos,input.slice(pos,at))
      pos = at+value.length
      if (value.startsWith('"')) { string(value,offset+at); continue }
      if (['var','val'].includes(prev) || next === 'in') properties.add(value)
      let kind = ''
      if (/^\/[/*]/.test(value)) kind = 'comment'
      else if (value === '@' || prev === '@') kind = 'annotation'
      else if (keywords.has(value)) kind = 'kw'
      else if (/^\d+$/.test(value)) kind = 'number'
      else if (properties.has(value)) kind = 'field'
      else if (tags.has(value) || (value.startsWith('`') && infoFor(value))) kind = 'fn'
      else if (/^[A-Z]/.test(value)) kind = 'type'
      else if (next === '=' && /^[a-zA-Z_]/.test(value)) kind = 'param'
      else if (value === 'ref' || value === 'computed') kind = 'state'
      else if (tags.has(value) || next === '(' && /^\w+$/.test(value)) kind = 'fn'
      emit(offset+at, value, kind)
    }
    emit(offset+pos,input.slice(pos))
  }
  scan(code,0)
  return { parts, pairs }
}

function receiverType(value, args) {
  // Resolve a supported chain, including calls such as name.trim().uppercase().
  const chain = value.match(/(?:[A-Za-z_]\w*|"[^"\n]*"|\d+)(?:\.\w+(?:\(\))?)*$/)?.[0]
  if (!chain) return
  const [base,...rest] = chain.split('.')
  let type = base.startsWith('"') ? 'text' : /^\d+$/.test(base) ? 'number' : args.find(x => x.name === base)?.type
  for (const item of rest) {
    const key = item.replace(/\(\)$/,'')
    const member = members.get(key)
    if (!type || !member || member.label !== item || (type !== 'text' && key !== 'toString')) return
    type = member.type
  }
  return type
}


// Discard local bindings when the cursor leaves their braces. Incomplete
// lines and declarations are common here; no successful preview is required.
export function bindingsAt(code,at) {
  const tokens=tokenize(code.slice(0,at),true)
  const scopes=[new Map()]
  const val=i=>tokens[i]?.value
  for(let i=0;i<tokens.length;i++) {
    const s=val(i)
    if(s==='{') scopes.push(new Map())
    if(s==='}' && scopes.length>1) scopes.pop()
    if(['val','var','fun'].includes(s)) {
      const name=val(i+1)
      if(!name || name==='body') continue
      const first=val(i+3)
      const type=val(i+2)===':'?aliases[val(i+3)]:
        ['ref','shallowRef'].includes(first) && val(i+4)==='<' && val(i+6)==='>'?aliases[val(i+5)]:null
      const initial=first==='ref'||first==='shallowRef'||first==='computed'?val(i+5):first
      const inferred=s==='fun'?'fn':first==='listOf'||first==='arrayOf'?'items':
        initial?.startsWith('"')?'text':['true','false'].includes(initial)?'flag':first==='computed'||/^\d/.test(initial)?'number':'unknown'
      scopes.at(-1).set(name,{name,type:type??inferred,mutable:s==='var'})
    }
    if(s==='for' && val(i+3)==='in') scopes.at(-1).set(val(i+2),{name:val(i+2),type:'text'})
    if(s==='->' && val(i-1)) scopes.at(-1).set(val(i-1),{name:val(i-1),type:'unknown'})
  }
  return [...new Map(scopes.flatMap(s=>[...s])).values()]
}

function owners(tokens) {
  const stack=[]
  for (let i=0;i<tokens.length;i++) {
    const v=tokens[i].value
    if (v==='(' || v==='{') {
      const prev=tokens[i-1]?.value
      stack.push({ token:v, name:prev==='='?tokens[i-2]?.value:prev, at:tokens[i].at })
    }
    if(v===')'||v==='}') stack.pop()
  }
  return stack
}
const common = ['div','span','text','p','button','input','h1','h2','strong','ul','li','ElButton','ElCard','ElInput','ElTag','ElSwitch','ElRow','ElCol','ElSelect','ElOption']
const widgets = [...new Set([...common,...Object.keys(catalog)])]
const quick = { text:'text("")', button:'button("按钮", onClick = {  })', ElButton:'ElButton(type = "primary") { text("按钮") }',
  ElCard:'ElCard(header = "标题") { text("内容") }', ElTag:'ElTag { text("标签") }', ElDivider:'ElDivider()',
  ElAlert:'ElAlert(title = "提示", type = "info")' }

// Inspect only this call's arguments, including a trailing block to the right
// of the caret. Commas inside strings, calls and event handlers don't count.
function tagArguments(code,open,editingAt) {
  const used=new Set()
  const tokens=tokenize(code.slice(open+1),true).filter(t=>!/^\/[/*]/.test(t.value))
  let depth=0, start=true, first=true
  for (const [i,t] of tokens.entries()) {
    const v=t.value
    if (!depth && v===')') {
      if (tokens[i+1]?.value==='{') used.add('content')
      break
    }
    if (!depth && v===',') { start=true; first=false; continue }
    if (start) {
      if (open+1+t.at!==editingAt) {
        if (tokens[i+1]?.value==='=') used.add(v)
        else if (first) used.add('content')
      }
      start=false
    }
    if (['(','{','['].includes(v)) depth++
    if ([')','}',']'].includes(v) && --depth<0) break
  }
  return used
}

export function suggestions(code,at,manual=false) {
  const tokens = tokenize(code.slice(0,at),true)
  const last=tokens.at(-1)
  if (/^\/[/*]/.test(last?.value)) return null
  const args=bindingsAt(code,at)
  const owner=owners(tokens).at(-1)
  const spec=infoFor(owner?.name)
  let prefix=code.slice((owner?.at??-1)+1,at)
  let interpolation=false
  let choices
  if(last?.value.startsWith('"') && !/^"(?:[^"\\]|\\.)*"$/.test(last.value)) {
    const template=last.value.match(/(?<!\\)\$(?:\{([^}]*)|([A-Za-z_]\w*)?)$/)
    const prop=tokens.at(-3)?.value
    if(template) { interpolation=true; prefix=template[1]??template[2]??'' }
    else if (spec?.choices?.[prop]) { choices=spec.choices[prop];prefix=last.value.slice(1) }
    else return null
  }
  const fragment=prefix.match(/[a-zA-Z_]\w*$/)?.[0]??''
  const before=prefix.slice(0,prefix.length-fragment.length)
  const start=at-fragment.length
  let end=at+(code.slice(at).match(/^\w+/)?.[0].length??0)
  const rows=[]
  function add(label,result,kind,insert=label) {
    if (label.toLowerCase().startsWith(fragment.toLowerCase()) && (manual||fragment!==label)) {
      rows.push({label,result,kind,insert})
    }
  }
  if (choices) {
    for(const value of choices) add(value,'String','keyword')
  } else if (before.endsWith('.')) {
    const type=receiverType(before.slice(0,-1),args)
    if(!type) return null
    if(code.startsWith('()',end)) end+=2
    for (const [key,member] of members) {
      if(type!=='text' && key!=='toString') continue
      const call=member.label.endsWith('()')
      add(member.label,labels[member.type],call?'method':'variable',call && code[end]==='('?key:member.label)
    }
  } else if (manual || fragment || interpolation) {
    if(!interpolation && owner?.token==='(' && spec && /(?:^|,)\s*$/.test(before)) {
      const used=spec.textContent ? tagArguments(code,owner.at,start) : null
      if (used && !used.has('content')) {
        if (!before.trim() && !/^\s*=/.test(code.slice(end))) {
          for (const arg of args) if (arg.type==='text') add(arg.name,'String','variable')
        }
        add('content','String','variable',/^\s*=/.test(code.slice(end))?'content':'content = ""')
      }
      const priority=['vModel','type','placeholder','onClick','disabled','id','title','header','className','style']
      for(const key of [...new Set([...priority,...Object.keys(spec.props)])]) {
        if(!Object.hasOwn(spec.props,key) || (used ? used.has(key) : new RegExp('\\b'+key+'\\s*=').test(before))) continue
        const type=spec.props[key]
        const suffix=/^\s*=/.test(code.slice(end))?'':type==='Callback'?' = {  }':type==='String'?' = ""':' = '
        add(key,type,'variable',key+suffix)
      }
    } else {
      const action=owner?.token==='{' && /^on[A-Z]/.test(owner.name) && !before.trim()
      const model=/\b(?:vModel|bindModelValue)\s*=\s*$/.test(before)
      const writingText=spec?.textContent && !interpolation && /\bcontent\s*=\s*$/.test(before)
      for(const b of args) {
        if ((model || (action && !before.trim())) && !b.mutable) continue
        if (writingText && !['text','unknown','fn'].includes(b.type)) continue
        if (owner?.name === 'text' && b.type === 'items' && !interpolation) continue
        add(b.name,labels[b.type],b.type==='fn'?'method':'variable',b.type==='fn'?b.name+'()':b.name)
        if(action && b.type==='number' && !/^\s*(?:\+\+|--|[+\-*/]?=)/.test(code.slice(end))) {
          for(const op of ['++','--',' += 1',' -= 1']) add(b.name+op,'更新状态','snippet')
        }
      }
      if(!model && !interpolation && !action && !writingText) {
        if(owner?.token==='(' || /=\s*$/.test(before)) for(const bool of ['true','false']) add(bool,'Boolean','keyword')
        if(owner?.token!=='(' && !/=\s*$/.test(before)) {
          const inCall=/^\s*[(\{]/.test(code.slice(end))
          for(const name of widgets) {
            const def=infoFor(name)
            if (def?.textContent) {
              const tag=name==='var'?'`var`':name
              if (inCall) add(name,'KVUI','method',tag)
              else {
                add(name,'KVUI · String','method',quick[name]??tag+'("")')
                add(name,'KVUI · RenderFun','method',tag+' {  }')
              }
              continue
            }
            const content=def?.component ? 'Element Plus':'KVUI'
            const hasBody=def?.tag ? def.blockContent : def?.slots?.includes('default')
            let insert=quick[name]??(hasBody ? name+' {  }' : name+'()')
            const modelArg=args.find(a=>a.mutable && a.type===(name==='ElSwitch'?'flag':'text'))
            if(['input','ElInput','ElSwitch'].includes(name) && modelArg) insert=name+'(vModel = '+modelArg.name+')'
            if(inCall) insert=name
            add(name,content,'method',insert)
          }
          for(const kw of ['if','for','val','var','ref','computed','RenderFun','slot']) add(kw,'Kotlin','keyword')
        }
      }
    }
  }
  return rows.length ? {start,end,rows:rows.slice(0,30)} : null
}
