// Compile the DSL to render closures over a lexical environment. No JS source
// is constructed from user input. The K2 worker handles general Kotlin files.
import { shallowRef, computed, vModelDynamic } from 'vue'
import { Parser, expr, diagnostic, limited, local } from './expression.mjs'
import { aliases, infoFor, splitProgram } from './layout.mjs'

const updates = new Map([
  ['++',x=>x+1], ['--',x=>x-1], ['=',(_,y)=>y],
  ['+=',(x,y)=>x+y], ['-=',(x,y)=>x-y], ['*=',(x,y)=>x*y], ['/=',(x,y)=>Math.trunc(x/y)]
])
const invalidProps = new Set(['__proto__','constructor','prototype','innerHTML','outerHTML','srcdoc','is','ref','ref_for','ref_key'])
const noop = () => {}
function tick(ctx) {
  if (--ctx.left<0) throw Error('预览内容过多，请减少循环次数')
}
function output() {
  return { children:[], slots:Object.create(null) }
}

class Compiler extends Parser {
  // Vue refs and computed values are allocated per mounted instance.
  variableDeclaration() {
    const mutable = this.take('var')
    if (!mutable) this.require('val')
    const name=this.name()
    let declared
    if(this.take(':')) {
      declared=aliases[this.name()]
      if(!declared) this.advanced(this.token(-1))
      if (this.take('<')) { this.name(); this.require('>') }
    }
    let mode='local'
    if (this.take('by')) {
      mode=this.name()
      if(!['ref','shallowRef','computed'].includes(mode)) this.advanced(this.token(-1))
      if (this.take('<')) { declared=aliases[this.name()]; this.require('>') }
      this.require(mode==='computed'?'{':'(')
    } else this.require('=')
    const value=this.expression()
    if (declared) this.expect(value,declared)
    if (mode!=='local') this.require(mode==='computed'?'}':')')
    const type=declared ?? value.type
    this.bindings.set(name,{ name,type, mutable:mutable && mode!=='computed' })
    return env=>{
      const cell = mode==='computed' ? computed(()=>value.read(env)) : shallowRef(value.read(env))
      env.set(name,cell)
    }
  }

  block(element, close, scoped = true) {
    const outer=this.bindings
    if(scoped) this.bindings=new Map(outer)
    const ops=[]
    while(this.token() && (!close || this.word()!==close)) {
      if(this.take(';')) continue
      const before=this.at
      ops.push(this.statement(element))
      if(this.at<=before) this.fail('语句读取失败')
    }
    if(close) this.require(close)
    this.bindings=outer
    return (env,out,ctx)=>{
      const scope=scoped?new Map(env):env
      for (const op of ops) { tick(ctx); op(scope,out,ctx) }
    }
  }
  group(element) {
    return this.take('{') ? this.block(element,'}') : this.statement(element)
  }
  loop(element,key,items) {
    const lambda = !key
    if (lambda) {
      this.require('{')
      key=this.word(1)==='->' ? this.name() : 'it'
      this.take('->')
    }
    const outer=this.bindings
    this.bindings=new Map(outer).set(key,{name:key,type:'unknown'})
    const body=lambda ? this.block(element,'}') : this.group(element)
    this.bindings=outer
    return (env,out,ctx)=>{
      for (const item of limited(items.read(env))) {
        tick(ctx)
        body(local(env,key,item),out,ctx)
      }
    }
  }
  statement(element) {
    if(this.word()==='var'||this.word()==='val') return this.variableDeclaration()
    if(this.take('if')) {
      this.require('(')
      const test=this.expect(this.expression(),'flag')
      this.require(')')
      const yes=this.group(element), no=this.take('else')?this.group(element):noop
      return (env,out,ctx)=>(test.read(env)?yes:no)(env,out,ctx)
    }
    if(this.take('for')) {
      this.require('(')
      const key=this.name()
      this.require('in')
      const items=this.expression()
      this.require(')')
      return this.loop(element,key,items)
    }
    if(this.take('repeat')) {
      this.require('(')
      const total=this.expect(this.expression(),'number')
      this.require(')')
      return this.loop(element,null,expr('items',env=>{
        const n=total.read(env)
        if(n>500) throw Error('单次循环最多 500 次')
        return Array.from({length:n},(_,i)=>i)
      }))
    }
    if (this.word(1)==='.' && this.word(2)==='forEach') {
      const items=this.variable(this.token())
      this.at+=3
      return this.loop(element,null,items)
    }
    if (updates.has(this.word(1))) {
      if (element) this.fail('请在事件回调中修改状态')
      const target=this.token(), name=this.name(), op=this.word()
      this.at++
      const binding=this.bindings.get(name)
      if (!binding?.mutable) this.fail('只能更新可写变量 '+name,target)
      const value=['++','--'].includes(op)?null:this.expression()
      if (!value && binding.type!=='number') this.fail('自增和自减需要数字',target)
      if (value) this.expect(value,binding.type)
      return env=>{
        const cell=env.get(name)
        cell.value=updates.get(op)(cell.value,value?.read(env))
      }
    }
    if (this.bindings.get(this.word())?.type==='fn') {
      if (element) this.advanced()
      const call=this.expression()
      return env=>call.read(env)
    }
    if (!element) this.advanced()
    if(this.take('text')) {
      this.require('(')
      if(this.word()==='value' && this.word(1)==='=') this.at+=2
      const value=this.expression()
      this.require(')')
      return (env,out)=>out.children.push(String(value.read(env)))
    }
    if(this.take('slot')) {
      this.require('(')
      const name=this.expect(this.expression(),'text')
      this.require(')')
      this.require('{')
      const content=this.block(true,'}')
      return (env,out,ctx)=>{
        const key=name.read(env)
        out.slots[key]=()=>thisNodes(content,env,ctx).children
      }
    }
    return this.node()
  }
  handler() {
    const outer=this.bindings
    this.require('{')
    const key=this.word(1)==='->' ? this.name() : 'it'
    this.take('->')
    this.bindings=new Map(outer).set(key,{type:'unknown',name:key})
    const action=this.block(false,'}')
    this.bindings=outer
    return env=>value=>action(local(env,key,value),null,{left:5000})
  }

  node() {
    const t=this.token()
    const name=this.word()?.startsWith('`') ? this.tokens[this.at++].value : this.name()
    const spec=infoFor(name)
    if(!spec) this.fail('未识别的组件 '+name+'，可尝试 K2 编译',t,true)
    const bindings=[]
    const used=new Set()
    let model, child, booleanModel=false
    const hasArgs=this.take('(')
    if(hasArgs) {
      while(!this.take(')')) {
        const token=this.token()
        const named=this.word(1)==='='
        if (!named && (used.size || !spec.textContent)) {
          if (spec.component) this.advanced(token)
          this.fail('请使用具名参数，例如 id = "intro"',token)
        }
        const key=named ? this.name() : 'content'
        if (named) this.require('=')
        if(used.has(key)) this.fail('重复的参数 '+key,token)
        used.add(key)
        if (spec.tag && key==='content') {
          if (!spec.blockContent) this.fail(name+' 不能包含子节点',token)
          if (named && this.take('{')) {
            child=this.block(true,'}')
          } else if (!(named && this.take('null'))) {
            if (!spec.textContent) this.fail(name+' 不支持直接传入文本，请使用内容块',token)
            const start=this.token()
            const value=this.expect(this.expression(),'text',start)
            bindings.push([key,env=>{
              const text=value.read(env)
              if (typeof text!=='string') this.fail('文本内容需要 String',start)
              return text
            }])
          }
        } else if(key==='vModel'||key==='bindModelValue') {
          if (model || used.has('modelValue') || used.has('onUpdateModelValue')) this.fail('不能重复绑定 modelValue',token)
          if (!spec.props.vModel) this.advanced(token)
          const target=this.token()
          model=this.name()
          if (!this.bindings.get(model)?.mutable) this.fail('vModel 需要可写变量',target)
          booleanModel=this.bindings.get(model).type==='flag'
        } else {
          if (model && ['modelValue','onUpdateModelValue'].includes(key)) this.fail('不能重复绑定 modelValue',token)
          if (invalidProps.has(key) || /^on[a-z]/.test(key)) this.fail('预览不支持属性 '+key,token)
          if (!Object.hasOwn(spec.props,key) && !['id','className','style','key','title','onClick'].includes(key)) this.advanced(token)
          const actual=spec.wire[key] ?? key
          if (this.word()==='{') {
            if(!/^on[A-Z]/.test(key)) this.advanced(token)
            bindings.push([actual,this.handler()])
          } else {
            const value=this.expression()
            const type=aliases[spec.props[key]]
            if(type && !['modelValue','value'].includes(key)) this.expect(value,type)
            bindings.push([actual,value.read])
          }
        }
        if(this.take(')')) break
        this.require(',')
      }
    }
    const hasBody=this.take('{')
    if(!hasArgs && !hasBody) this.fail(name+' 后需要 () 或 { … }',t)
    if(hasBody && spec.tag && !spec.blockContent) this.fail(name+' 不能包含子节点',t)
    if (hasBody && spec.tag && used.has('content')) this.fail('不能同时提供 content 和尾随内容块',this.token(-1))
    if (hasBody) child=this.block(true,'}')
    if(this.word()==='.') this.advanced()
    return (env,out,ctx)=>{
      const type=spec.tag ?? ctx.components[spec.component]
      if(!type) throw Error('组件没有加载成功 '+name)
      const props=Object.create(null)
      const content=output()
      for(const [key,read] of bindings) {
        if (spec.tag && key==='content') content.children.push(read(env))
        else props[key]=read(env)
      }
      if (child) child(env,content,ctx)
      if(content.children.length) content.slots.default=()=>content.children
      const node={type,props,slots:content.slots}
      if(model) {
        const cell=env.get(model)
        props['onUpdate:modelValue']=v=>{cell.value=booleanModel ? Boolean(v) : v}
        if (spec.tag) {
          node.directive=vModelDynamic
          node.value=cell.value
        } else props.modelValue=cell.value
      }
      out.children.push(node)
    }
  }
}

function thisNodes(render,env,ctx) {
  const out=output()
  render(env,out,ctx)
  return out
}

function compileState(code,tokens) {
  const parser = new Compiler(code,tokens)
  const init=[]
  while(parser.token()) {
    if (['private','internal','public','protected',';'].includes(parser.word())) { parser.at++; continue }
    if(parser.word()==='val'||parser.word()==='var') init.push(parser.variableDeclaration())
    else if(parser.take('fun')) {
      const name=parser.name()
      parser.require('(')
      const outer=parser.bindings, params=[]
      parser.bindings=new Map(outer)
      while(!parser.take(')')) {
        const key=parser.name()
        parser.require(':')
        const type=aliases[parser.name()] ?? 'unknown'
        parser.bindings.set(key,{name:key,type})
        params.push(key)
        if (parser.take(')')) break
        parser.require(',')
      }
      if(parser.take(':')) parser.name()
      const run=parser.take('=') ? parser.expression().read : parser.group(false)
      parser.bindings=outer
      outer.set(name,{name,type:'fn'})
      init.push(env=>env.set(name,{value:(...values)=>{
        const localScope=new Map(env)
        params.forEach((param,i)=>localScope.set(param,{value:values[i]}))
        return run(localScope,null,{left:5000})
      }}))
    } else parser.advanced()
  }
  return {
    bindings:parser.bindings,
    create() {
      const env=new Map()
      for (const op of init) op(env)
      return env
    }
  }
}

// A RenderFun-only edit reuses declarations, computed getters and state.
// Replacing the declarations or explicitly resetting starts a fresh instance.
export function createSession() {
  let last, checked
  function compile(code, components = {}, reset = false) {
    const { signature,declarations,body } = splitProgram(code)
    const reuse = !reset && last?.signature===signature && code!==last.code
    const state = reuse ? last.state : compileState(code,declarations)
    const render = new Compiler(code,body,state.bindings).block(true,null)
    const env = reuse ? last.env : state.create()
    const program = {render:()=>thisNodes(render,env,{components,left:5000}).children}
    // Resolve symbols and properties before replacing a working preview.
    program.render()
    last={signature,state,env,code}
    return {program,reuse,env}
  }
  compile.diagnose = code=>{
    try {
      const {signature,declarations,body}=splitProgram(code)
      if (checked?.signature !== signature) checked={signature, bindings:compileState(code,declarations).bindings}
      new Compiler(code,body,checked.bindings).block(true,null)
      return null
    } catch (e) { return e }
  }
  return compile
}
