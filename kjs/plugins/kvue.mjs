// This plugin knows about KVUE and the public Vue component contract only.
// The original default export remains a Vue object, including across aliases.
export default {
  name:"kvue",
  projectExports({files}) {
    return files.filter(f=>f.file.endsWith("KVueGenerated.kt")).flatMap(file=>vueExports(file.read()))
  },
  projectDsl,
  dslOwner(name,ctx) {
    const owner=/^([A-Z]\w*?)(Vue|Node|Instance)$/.exec(name)?.[1]
    if(owner && ctx && !ctx.exports.has(owner) && defaultName(ctx.module)===owner) return "default"
    return owner
  },
  lowerings:{
    render:{
      adapter:"com.IceCreamQAQ.KVUE.kjs.render",
      context:"com.IceCreamQAQ.KVUE.vdom.RenderGroup",
      result:"com.IceCreamQAQ.KVUE.vdom.knode.ElementNode"
    }
  },
  generate(symbol) {
    const vue = symbol.metadata?.vue
    if (!vue) return
    return {overloads:(symbol.metadata.variants ?? [vue]).map(invocation)}
    function invocation(vue) {
      const capital=name=>name[0].toUpperCase()+name.slice(1)
      const handlers = vue.events.map(({name,args})=>({
        name:"on"+name.split(/[-:]/).map(capital).join(""),key:"on"+capital(name),
        optional:true,type:["function","",...args,["void",""]]
      }))
      const slots=vue.slots.map(({name,args,optional})=>{
        const fn=["function","",...args,["kotlin","com.IceCreamQAQ.KVUE.vdom.RenderFun"]]
        return {
          name:"slot"+name.split(/[-:]/).map(capital).join(""),key:"slot:"+name,optional,
          type:optional ? ["nullable","",fn] : fn
        }
      })
      const ref=vue.expose ? [{name:"onExpose",key:"ref",optional:true,
        type:["function","",["nullable","",vue.expose],["void",""]]}] : []
      const props=vue.props.map(p=>({
        ...p,name:argumentName(p.name),type:flag(p)?["nullable","",p.type]:p.type
      }))
      return {operation:"render",generics:vue.generics,parameters:[...props,...handlers,...ref,...slots]}
    }
  },
  kotlin:`package com.IceCreamQAQ.KVUE.kjs

import com.IceCreamQAQ.KVUE.ComponentInstance
import com.IceCreamQAQ.KVUE.ComponentRef
import com.IceCreamQAQ.KVUE.JsComponentDefinition
import com.IceCreamQAQ.KVUE.annotation.SlotDeclaration
import com.IceCreamQAQ.KVUE.annotation.VBind
import com.IceCreamQAQ.KVUE.vdom.*
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
import dev.kjs.jsinfer

// All projections use these same operations. No per-export adapter is compiled.
internal fun renderBlock(block: RenderGroup.() -> Unit) = RenderFun(block)
internal fun contentBlock(block: ComponentContentScope.() -> Unit) = ComponentContent<ComponentContentScope>(block)
internal fun slotBlock(block: SlotScope.() -> Unit) = SlotContent<SlotScope>(block)

@SlotDeclaration
internal fun namedSlot(scope: ComponentContentScope, key: String, block: SlotContent<SlotScope>?) {
    if (block != null) scope.slot(key, block)
}
internal fun readSlot(scope: SlotScope, key: String): dynamic = scope.slotProp<Any?>(key)
internal fun event(node: ElementNode, key: String, handler: Any): ElementNode =
    node.apply { listener(key, handler) }
internal fun callback(node: ElementNode, key: String, handler: Any): ElementNode =
    node.apply { appendCallback(key, handler) }
internal fun attach(node: ElementNode, ref: ComponentRef<*>): ElementNode =
    node.apply { componentRef(ref) }
internal fun definition(component: jsinfer, label: String) = JsComponentDefinition(component, label)
internal fun reference(component: jsinfer) = ComponentRef(::ComponentInstance)
internal fun field(instance: ComponentInstance, name: String): dynamic = instance.asDynamic()[name]
internal fun updateField(instance: ComponentInstance, name: String, value: Any?) { instance.asDynamic()[name] = value }
internal fun invokeExposed(instance: ComponentInstance, name: String, vararg args: Any?): dynamic {
    val proxy = instance.asDynamic()
    return proxy[name].apply(proxy, args)
}
// Use the same @VBind model policy as the generated KMP entry. The event
// is intentionally broad here so the KVUE transform converts on update.
internal fun <V> booleanModel(props: dynamic, valueKey: String, eventKey: String,
    @VBind(prop="modelValue",event="change") target: Any? = null,
    modelValue: Any? = null, change: ((Any?)->Unit)? = null) {
    checkNotNull(change) { "The framework binding transform did not run" }
    props[valueKey] = modelValue
    props[eventKey] = change
}

// Only selected for an exact string | number pair and a non-null String.
internal fun <V> textModel(props: dynamic, valueKey: String, eventKey: String,
    @VBind(prop="value",event="change") target: Any? = null,
    value: Any? = null, change: ((String)->Unit)? = null) {
    val update = checkNotNull(change) { "The framework binding transform did not run" }
    props[valueKey] = value
    props[eventKey] = { next: Any ->
        require(next is String || next is Number)
        update(next.toString())
    }
}

internal fun <V> bind(props: dynamic, valueKey: String, eventKey: String,
    @VBind(prop="value",event="change") target: Any? = null,
    value: Any? = null, change: ((V)->Unit)? = null) {
    checkNotNull(change) { "The framework binding transform did not run" }
    props[valueKey] = value
    props[eventKey] = change
}

internal fun render(component: jsinfer, group: RenderGroup, props: dynamic): ElementNode {
    val node = ElementNode(component)
    configure(node, props)
    val content = props["dsl:content"].unsafeCast<ComponentContent<ComponentContentScope>?>()
    if (content != null) bindComponentContent(node, content, ::ComponentContentScope)
    group.addElement(node)
    return node
}

internal fun configure(node: ElementNode, props: dynamic) {
    for (key in js("Object.keys")(props).unsafeCast<Array<String>>()) {
        if (key == "dsl:content") continue
        if (key.startsWith("slot:")) {
            val callback = props[key]
            if (callback == null) continue
            node.slot(key.removePrefix("slot:")) {
                val block = callback(slotProps).unsafeCast<RenderFun>()
                with(block) { (this@slot as RenderGroup).invoke() }
            }
        } else {
            val input: Any? = props[key]
            when {
                input is com.IceCreamQAQ.KVUE.OptionalProp.Value<*> -> node.property(key, input.value)
                input === com.IceCreamQAQ.KVUE.OptionalProp.Omitted -> continue
                else -> node.property(key, input)
            }
        }
    }
}
`
}

// KSP owns the contract. Neither consumer has to parse Kotlin declarations.
export function vueExports(source) {
  const records=[]
  for (const match of source.matchAll(/^\/\/\s*KVUE_EXPORT_V1\s+([a-zA-Z0-9+/=]+)\s*$/gm)) {
    const [name,origin,factory,type,...rest]=Buffer.from(match[1],"base64").toString("utf8").split("\t")
    if (!type || rest.length || ![name,origin,factory].every(s=>/^[a-zA-Z_]\w*$/.test(s)))
      throw Error("Invalid KVUE export record")
    records.push({name,origin,factory,type})
  }
  return records
}

const runtime="com.IceCreamQAQ.KVUE"
const entry=name=>runtime+".kjs."+name
const dom=runtime+".vdom."
const upper=s=>s[0].toUpperCase()+s.slice(1)
const id=s=>/^[A-Za-z_][A-Za-z0-9_]*$/.test(s)
const argumentName=s=>s==="content"?"contentProp":s
const flag=p=>p.optional&&/^on[A-Z]/.test(p.name)&&p.type[0]==="function"
const nullable=t=>t[0]==="nullable"?t:["nullable","",t]
const unique=(used,key,suffix)=>{while(used.has(key))key+=suffix;used.add(key);return key}
const voidType=["void",""],unknown=["unknown",""]

function defaultName(module) {
  const base=module.replace(/\.[Vv][Uu][Ee]$/,"").split(/[./]/).at(-1)
  return base.split(/[-_]/).filter(Boolean).map(upper).join("")
}

// Build type data only. A component contributes no Kotlin or JS source.
function projectDsl(symbol,{packageName,kotlin}) {
  const vue=symbol.metadata?.vue
  const name=symbol.export==="default"?defaultName(symbol.module):symbol.export
  if (!vue || !id(name)) return
  const vars=vue.generics.map(g=>g.name)
  const args=vars.map(n=>["param",n])
  const exported=n=>kotlin(symbol.module+"."+n,...args)
  const host=name+"Vue", body="Content", ns="Slots", result=name+"Node", instance=name+"Instance"
  const local=n=>exported(host+"."+n)
  const ref=kotlin(runtime+".ComponentRef",exported(instance))
  const scopes=[],slotMethods=[],methods=[],writes=[]
  const members=new Set(), provisions=[]
  for(const slot of vue.slots) {
    const key=slot.name.replace(/[-:](\w)/g,(_,s)=>s.toUpperCase())
    if(!id(key))continue
    const fn=unique(members,key,"Slot")
    const record=slot.args[0]
    const fields=new Set(["slotProps","slotProp","render","addElement","addVNode","slot"])
    const props=record?.[0]==="record"?record.slice(2).flatMap(([mode,field,t])=>{
      const normalized=field.replace(/^\$/,"")
      if(!id(normalized))return []
      return [{name:unique(fields,normalized,"Prop"),returns:mode.endsWith("?")?nullable(t):t,
        adapter:entry("readSlot"),key:field}]
    }):[]
    scopes.push({name:fn,nestedIn:host+".SlotScopes",base:dom+"SlotScope",parameters:vars,members:props,
      sam:{type:dom+"SlotContent",factory:entry("slotBlock")}})
    const receiver=local("SlotScopes."+fn)
    const parameter="slot"+slot.name.split(/[-:]/).map(upper).join("")
    provisions.push({parameter,scope:ns,method:fn})
    const block=kotlin(dom+"SlotContent",receiver)
    slotMethods.push({name:fn,returns:voidType,adapter:entry("namedSlot"),key:slot.name,
      parameters:[{name:"content",type:slot.optional?nullable(block):block}]})
  }
  const callbacks=[...vue.props.filter(flag),...vue.events.map(e=>({
    name:"on"+e.name.split(/[-:]/).map(upper).join(""),key:"on"+upper(e.name),
    type:["function","",...e.args,voidType]
  }))]
  for(const cb of callbacks){
    const event=cb.key.startsWith("onUpdate:")||vue.events.some(e=>"on"+upper(e.name)===cb.key)
    methods.push({name:cb.name,returns:exported(result),key:cb.key,adapter:entry(event?"event":"callback"),
      parameters:[{name:"handler",type:cb.type}]})
    const match=/^onUpdate:(.+)$/.exec(cb.key)
    if(!match||cb.type.length!==4)continue
    const prop=vue.props.find(p=>p.key===match[1])
    if(!prop)continue
    const value=argumentName(prop.name)
    const text=cb.textUpdate && prop.type[0]==="union" && prop.type.length===4 &&
      prop.type.slice(2).map(t=>t[0]).sort().join(",")==="number,string"
    const coerce=text?{target:"kotlin.String",writer:entry("textModel")}:
      {target:"kotlin.Boolean",writer:entry("booleanModel")}
    for(const input of ["bind"+upper(value),...(value==="modelValue"?["vModel"]:[])])
      if(!vue.props.some(p=>p.name===input)) writes.push({name:input,value,change:cb.name,
        ...(value==="modelValue"?{coerce}:{})})
  }
  methods.push({name:"ref",returns:exported(result),adapter:entry("attach"),
    parameters:[{name:"target",type:ref}]})
  const exposed=[]
  for(const [mode,field,t] of vue.expose?.slice(2)??[]) {
    if(!id(field))continue
    if (t[0]==="function") exposed.push({name:field,returns:t.at(-1),adapter:entry("invokeExposed"),key:field,
      parameters:t.slice(2,-1).map((type,i)=>({name:"p"+i,type}))})
    else exposed.push({name:field,returns:mode.endsWith("?")?nullable(t):t,adapter:entry("field"),key:field,
      ...mode.startsWith("var")?{setter:entry("updateField")}:{}})
  }
  scopes.unshift(
    {name:host,base:"dev.kjs.jsinfer",exported:true,object:true,members:[
      {name:"definition",returns:kotlin(runtime+".JsComponentDefinition"),adapter:entry("definition"),key:symbol.runtime+":"+name},
      {name:"ref",generics:vue.generics,returns:ref,adapter:entry("reference"),parameters:[]}]},
    {name:"SlotScopes",nestedIn:host,base:"dev.kjs.jsinfer",members:[]},
    {name:body,nestedIn:host,base:dom+"ComponentContentScope",parameters:vars,
      sam:{type:dom+"ComponentContent",factory:entry("contentBlock"),preserveAnnotation:runtime+".annotation.SlotDeclaration"},
      members:[{name:"slots",returns:local(ns)}]},
    {name:ns,nestedIn:host,base:dom+"ComponentContentScope",parameters:vars,members:slotMethods},
    {name:instance,base:runtime+".ComponentInstance",parameters:vars,exported:true,members:exposed},
    {name:result,base:dom+"knode.ElementNode",parameters:vars,exported:true,returnsSelf:["slot"],members:methods})
  return {scopes,result,adapter:entry("render"),writer:entry("bind"),writes,
    samFactories:{[dom+"RenderFun"]:entry("renderBlock")},
    inputBox:{type:runtime+".OptionalProp",factory:runtime+".provided",omitted:runtime+".OptionalProp.Omitted"},
    parameters:[{name:"key",type:unknown,optional:true}],
    content:{members:provisions,body:vue.slots.some(s=>s.name==="default")?"slotDefault":undefined},
    trailing:{name:"content",key:"dsl:content",optional:true,type:kotlin(dom+"ComponentContent",local(body))}}
}
