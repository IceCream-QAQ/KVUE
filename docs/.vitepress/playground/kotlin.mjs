// K2/Wasm cannot load JVM compiler plugins. Supply a single-file entry point
// and expand simple writable bindings into KVUE's public runtime API.
import { tokenize } from './expression.mjs'
import catalog from '../../examples/build/playground/catalog.mjs'

const imports = [
  'com.IceCreamQAQ.KVUE.*','com.IceCreamQAQ.KVUE.annotation.*',
  'com.IceCreamQAQ.KVUE.vdom.*','com.IceCreamQAQ.KVUE.vdom.knode.*',
  'com.IceCreamQAQ.KVUE.kvui.*','demo.elementplus.*'
]

function expandBindings(source,tokens) {
  const stack = []
  let start = 0, result = ''
  for (let i = 0; i < tokens.length; i++) {
    const {value,at} = tokens[i]
    if (value === '(') stack.push(tokens[i-1]?.value)
    if (value === ')') stack.pop()
    if (!['vModel','bindModelValue'].includes(value) || tokens[i+1]?.value !== '=') continue
    const name = tokens[i+2]?.value
    if (!/^[a-zA-Z_]\w*$/.test(name) || ![',',')'].includes(tokens[i+3]?.value)) continue
    const component = catalog[stack.at(-1)]
    if (!component) continue
    const boxed = component.tag || component.props.modelValue?.startsWith('OptionalProp') || component.nullableModel
    const setter = 'onUpdateModelValue = { '+name+' = it.unsafeCast<'+modelType(tokens,name)+'>() }'
    result += source.slice(start,at)+'modelValue = '+(boxed?'provided('+name+')':name)+', '+setter
    start = tokens[i+2].at+name.length
  }
  return result + source.slice(start)
}
function modelType(tokens,name) {
  const idx = tokens.findIndex((t,i)=>t.value===name && tokens[i-1]?.value==='var')
  if (idx < 0) return 'String'
  if (tokens[idx+1]?.value === ':') return tokens[idx+2].value
  const value = tokens[idx+4]?.value
  if (['true','false'].includes(value)) return 'Boolean'
  if (/^[0-9]/.test(value)) return value.includes('.') ? 'Double' : 'Int'
  return 'String'
}

export function kotlinSource(source) {
  const tokens = tokenize(source,true).filter(t=>!/^\/[/*]/.test(t.value))
  if (tokens.some((t,i)=>t.value==='fun' && tokens[i+1]?.value==='main')) return { code:source, lines:0 }
  const at = tokens.findIndex((t,i)=>t.value==='class' && tokens[i+2]?.value===':' && tokens[i+3]?.value==='Component')
  const name = at < 0 ? 'PlaygroundRoot' : tokens[at+1]?.value
  let body = expandBindings(source,tokens)
  const declared = body.match(/^\s*package\s+[\w.]+\s*\n/)?.[0] ?? ''
  body = body.slice(declared.length)
  let prefix = imports.map(pkg=>'import '+pkg+'\n').join('')
  if (at < 0) {
    prefix += 'class PlaygroundRoot : Component() {\n    override val body = '
    if (tokens[0]?.value !== 'RenderFun') prefix += 'RenderFun {\n'
    else prefix += '\n'
    body += tokens[0]?.value !== 'RenderFun' ? '\n}\n}' : '\n}'
  }
  const entry = `\nfun main() {\n    createApp(ComponentDefinition("${name}", factory = { ${name}() })).mount("#app")\n}\n`
  return { code:declared+prefix+body+entry, lines:prefix.split('\n').length-1 }
}
