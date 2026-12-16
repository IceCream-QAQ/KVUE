// Lex the current buffer (including unfinished lines when editing). Offsets
// remain UTF-16 offsets so the same tokens can drive textarea diagnostics.
export function tokenize(source, editing = false) {
  if (!editing && source.length > 16384) throw Error('示例源码最多 16384 个字符')
  const token = /\s+|\/\/[^\n]*|\/\*[\s\S]*?(?:\*\/|$)|"""[\s\S]*?(?:"""|$)|'(?:[^'\\\n]|\\.)*(?:'|(?=\n|$))|"(?:[^"\\\n]|\\.)*("|\\?(?=\n|$))|`[A-Za-z_]\w*`|[A-Za-z_]\w*|\d+(?:\.\d+)?|\+\+|--|->|\.\.|&&|\|\||[+\-*/%=<>!]=|\S/gyu
  const tokens = []
  for (const match of source.matchAll(token)) {
    const value = match[0]
    if (!editing && value.startsWith('"""')) throw diagnostic(source,match.index,'多行原始字符串需要 K2 编译',value.length,true)
    if (!editing && value.startsWith('"') && match[1] !== '"') throw diagnostic(source,match.index,'字符串缺少结束引号',value.length)
    if (!editing && value.startsWith('/*') && !value.endsWith('*/')) throw diagnostic(source,match.index,'注释缺少 */')
    if (!/^\s/.test(value) && (editing || !/^\/[/*]/.test(value))) tokens.push({ value, at:match.index })
  }
  return tokens
}

export function diagnostic(code,offset,message,length=1,k2=false) {
  const line = code.slice(0,offset).split('\n').length
  return Object.assign(Error('第 '+line+' 行 · '+message),{ line,offset,length, k2, fixed:k2 })
}

export const labels = { number:'Int', text:'String', flag:'Boolean', items:'List', unknown:'Any', fn:'函数' }
export const members = new Map([
  ['uppercase', { label:'uppercase()', type:'text', apply:s=>s.toUpperCase() }],
  ['lowercase', { label:'lowercase()', type:'text', apply:s=>s.toLowerCase() }],
  ['trim', { label:'trim()', type:'text', apply:s=>s.trim() }],
  ['reversed', { label:'reversed()', type:'text', apply:s=>Array.from(s).reverse().join('') }],
  ['length', { label:'length', type:'number', apply:s=>s.length }],
  ['toString', { label:'toString()', type:'text', apply:String }]
])
const precedence = new Map([['||',1],['&&',2],['==',3],['!=',3],['is',4],['<',4],['>',4],['<=',4],['>=',4],
  ['..',5],['until',5],['+',6],['-',6],['*',7],['/',7],['%',7]])
const binary = new Map([
  ['+', (x,y)=>x+y], ['-',(x,y)=>x-y], ['*',(x,y)=>x*y], ['/',(x,y)=>Math.trunc(x/y)], ['%',(x,y)=>x%y],
  ['==',(x,y)=>x===y], ['!=',(x,y)=>x!==y], ['>',(x,y)=>x>y], ['<',(x,y)=>x<y], ['>=',(x,y)=>x>=y], ['<=',(x,y)=>x<=y]
])
export const expr = (type,read) => ({ type,read })
const literal = (type,value) => expr(type,()=>value)
export function local(env, key, value) {
  const scope = new Map(env)
  scope.set(key,{value})
  return scope
}
export function limited(items) {
  if (!Array.isArray(items) || items.length > 500) throw Error('预览列表最多 500 项')
  return items
}

export class Parser {
  constructor(code,tokens,bindings = new Map()) {
    this.code = code
    this.tokens = tokens
    this.at = 0
    this.bindings = new Map(bindings)
  }
  token(n=0) { return this.tokens[this.at+n] }
  word(n=0) { return this.token(n)?.value }
  fail(message,t=this.token(),k2=false) {
    throw diagnostic(this.code,t?.at ?? this.code.length,message,t?.value.length,k2)
  }
  advanced(t=this.token()) { this.fail('此写法需要 Kotlin/JS 编译',t,true) }
  take(s) {
    if (s !== this.word()) return false
    this.at++
    return true
  }
  require(s) { if (!this.take(s)) this.fail('此处需要 '+s) }
  name() {
    if (!/^[A-Za-z_]\w*$/.test(this.word() ?? '')) this.fail('此处需要名称')
    return this.tokens[this.at++].value
  }
  expect(x,type,at=this.token(-1)) {
    if (x.type !== type && x.type !== 'unknown' && type !== 'unknown') {
      this.fail('此处需要 '+labels[type]+'，实际为 '+labels[x.type],at)
    }
    return x
  }
  variable(t) {
    const info = this.bindings.get(t.value)
    if (!info) this.fail('当前作用域找不到 '+t.value,t,true)
    return expr(info.type,env=>env.get(t.value).value)
  }
  template(t) {
    const s=t.value
    const chunks=[]
    const escapes = new Map([['\\','\\'],['"','"'],["'","'"],['n','\n'],['r','\r'],['t','\t'],['b','\b'],['$','$']])
    let text=''
    for(let i=1;i<s.length-1;i++) {
      if(s[i]==='\\') {
        if(!escapes.has(s[++i])) this.advanced(t)
        text+=escapes.get(s[i])
      } else if (s[i]==='$' && /[A-Za-z_{]/.test(s[i+1])) {
        if(text) chunks.push(text)
        text=''
        if(s[i+1]==='{') {
          const end = s.indexOf('}',i+2)
          if (end < 0) this.fail('字符串模板缺少 }',t)
          const parts = tokenize(s.slice(i+2,end)).map(p=>({...p,at:t.at+i+2+p.at}))
          const parser = new Parser(this.code,parts,this.bindings)
          chunks.push(parser.expression().read)
          if (parser.token()) parser.advanced()
          i=end
        } else {
          const key=s.slice(i+1).match(/^\w+/)[0]
          chunks.push(this.variable({value:key,at:t.at+i+1}).read)
          i+=key.length
        }
      } else text+=s[i]
    }
    if (!chunks.length) return literal('text',text)
    return expr('text',env=>chunks.map(c=>typeof c==='string'?c:String(c(env))).join('')+text)
  }
  args() {
    this.require('(')
    const args=[]
    while (!this.take(')')) {
      if(this.word(1)==='=') this.at+=2
      args.push(this.expression().read)
      if (this.take(')')) break
      this.require(',')
    }
    return env=>args.map(a=>a(env))
  }
  atom() {
    const t=this.token()
    if(!t) this.fail('表达式不完整')
    const s=t.value
    this.at++
    if (s==='(') { const e=this.expression(); this.require(')'); return e }
    if (s==='!' || s==='+' || s==='-') {
      const e=this.expect(this.expression(8),s==='!'?'flag':'number')
      return expr(e.type,env=>s==='!' ? !e.read(env) : s==='-' ? -e.read(env) : e.read(env))
    }
    if(s==='if') {
      this.require('(')
      const test=this.expect(this.expression(),'flag')
      this.require(')')
      const yes=this.expression()
      this.require('else')
      const no=this.expression()
      return expr(yes.type===no.type?yes.type:'unknown',env=>test.read(env)?yes.read(env):no.read(env))
    }
    if(s.startsWith('"')) return this.template(t)
    if(/^\d/.test(s)) return literal('number',Number(s))
    if(s==='true'||s==='false') return literal('flag',s==='true')
    if(s==='null') return literal('unknown',null)
    if(['listOf','arrayOf','mutableListOf','emptyList'].includes(s)) return expr('items',this.args())
    if(s==='minOf'||s==='maxOf') {
      const args=this.args()
      return expr('number',env=>(s==='minOf'?Math.min:Math.max)(...args(env)))
    }
    if(this.word()==='(') {
      if(this.bindings.get(s)?.type!=='fn') this.advanced(t)
      const args=this.args()
      return expr('unknown',env=>env.get(s).value(...args(env)))
    }
    if(!/^\w/.test(s)) this.fail('表达式不完整',t)
    return this.variable(t)
  }
  member(base) {
    const token=this.token()
    const method=this.name()
    const f=base.read
    if(['filter','map'].includes(method)) {
      this.require('{')
      const key=this.word(1)==='->' ? this.name() : 'it'
      this.take('->')
      const outer=this.bindings
      this.bindings=new Map(outer).set(key,{type:'unknown'})
      const sub=this.expression()
      this.require('}')
      this.bindings=outer
      return expr('items',env=>limited(f(env))[method](value=>sub.read(local(env,key,value))))
    }
    if(method==='size') return expr('number',env=>f(env).length)
    if(method==='isEmpty'||method==='isNotEmpty'||method==='isBlank') {
      this.require('(');this.require(')')
      return expr('flag',env=>method==='isBlank' ? !f(env).trim() : Boolean(f(env).length)===(method==='isNotEmpty'))
    }
    if(['contains','startsWith','endsWith'].includes(method)) {
      const args=this.args()
      return expr('flag',env=>{
        let s=f(env)
        let [q,ignore]=args(env)
        if(ignore) { s=s.toLowerCase(); q=q.toLowerCase() }
        return method==='contains'?s.includes(q):s[method](q)
      })
    }
    if(method==='joinToString') {
      const args=this.args()
      return expr('text',env=>limited(f(env)).join(args(env)[0] ?? ', '))
    }
    const member=members.get(method)
    if (!member) this.fail('当前不支持方法 '+method+'，可使用 K2 编译',token,true)
    if (method!=='toString') this.expect(base,'text',token)
    if(member.label.endsWith('()')) { this.require('(');this.require(')') }
    return expr(member.type,env=>member.apply(f(env)))
  }
  expression(min=0) {
    let result=this.atom()
    while (this.take('.')) result=this.member(result)
    while ((precedence.get(this.word())??-1)>=min) {
      const op=this.word()
      this.at++
      if (op==='is') {
        const type=this.name(), read=result.read
        if (type!=='Boolean') this.advanced(this.token(-1))
        result=expr('flag',env=>typeof read(env)==='boolean')
        continue
      }
      const right=this.expression(precedence.get(op)+1)
      const a=result.read,b=right.read
      if(op==='&&'||op==='||') result=expr('flag',env=>op==='&&' ? a(env)&&b(env) : a(env)||b(env))
      else if(op==='..'||op==='until') {
        result=expr('items',env=>{
          const start=a(env), size=b(env)-start+(op==='..'?1:0)
          if (size>500) throw Error('预览列表最多 500 项')
          return Array.from({length:Math.max(0,size)},(_,i)=>i+start)
        })
      } else {
        const type=precedence.get(op)<5?'flag':op==='+'&&result.type==='text'?'text':'number'
        if(type==='number') {
          this.expect(result,'number')
          this.expect(right,'number')
        }
        const fn=binary.get(op)
        result=expr(type,env=>fn(a(env),b(env)))
      }
    }
    return result
  }
}
