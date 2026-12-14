import { tokenize, diagnostic } from './expression.mjs'
import catalog from '../../examples/build/playground/catalog.mjs'

export {catalog}
export const names = ['Counter','Greeting','Cart','FilterList','ElementDemo']
export const nativeVoid = new Set('area base br col embed hr img input link meta param source track wbr'.split(' '))
export const infoFor = name => Object.hasOwn(catalog,name) ? catalog[name] : null
export const aliases = { Int:'number', Double:'number', String:'text', Boolean:'flag', List:'items' }

// Boundaries come from the user's current file, never a starter template.
// Strings/comments are already tokens, so their braces do not affect nesting.
function closing(code,tokens,open) {
  if (tokens[open]?.value !== '{') throw diagnostic(code,tokens[open]?.at ?? code.length,'此处需要 {')
  let depth = 0
  for(let i=open;i<tokens.length;i++) {
    if(tokens[i].value==='{') depth++
    if(tokens[i].value==='}' && --depth===0) return i
  }
  throw diagnostic(code,tokens[open].at,'缺少对应的 }')
}
export function splitProgram(code) {
  const tokens = tokenize(code)
  const word = i=>tokens[i]?.value
  const klass = tokens.findIndex(t=>t.value==='class')
  const render = tokens.findIndex((t,i)=>t.value==='RenderFun' && word(i+1)==='{')
  if (klass < 0 && render < 0) {
    if(!tokens.length) throw diagnostic(code,0,'请输入组件或 RenderFun 内容')
    if(['fun','import','package','@'].includes(word(0))) throw diagnostic(code,0,'请使用 K2 编译此文件',1,true)
    return { signature:'', declarations:[], body:tokens }
  }
  if(render<0) throw diagnostic(code,0,'请声明 RenderFun 或使用 K2 编译',1,true)
  const end=closing(code,tokens,render+1)
  let declarations=[]
  if(klass>=0) {
    const start=tokens.findIndex((t,i)=>i>klass && t.value==='{')
    const finish=closing(code,tokens,start)
    if (word(klass+2)!==':' || word(klass+3)!=='Component' || render<=start || end>=finish || finish!==tokens.length-1 ||
        tokens.slice(0,klass).some(t=>['fun','var','val'].includes(t.value))) {
      throw diagnostic(code,tokens[klass].at,'该组件声明需要 K2 编译',5,true)
    }
    let i=render-1
    if (word(i)!=='=') throw diagnostic(code,tokens[render].at,'请将 RenderFun 赋给 body')
    if (word(i-1)==='RenderFun' && word(i-2)===':') i-=2
    if (word(i-1)!=='body' || word(i-2)!=='val' || word(i-3)!=='override') throw diagnostic(code,tokens[render].at,'此处需要 override val body')
    declarations=[...tokens.slice(start+1,i-3),...tokens.slice(end+1,finish)]
  } else if (render!==0 || end!==tokens.length-1) {
    throw diagnostic(code,0,'该写法需要 K2 编译',1,true)
  }
  const signature=JSON.stringify([word(klass+1),...declarations.map(t=>t.value)])
  return {signature,declarations,body:tokens.slice(render+2,end)}
}
