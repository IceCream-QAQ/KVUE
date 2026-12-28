// This adapter owns KVUE naming and all calls to KVUE's v1 bridges.
// It consumes the existing package's KSP classpath, with no IDE dependency.
import {vueExports} from "./kvue.mjs"

const prefix="com.IceCreamQAQ.KVUE."
const annotation=prefix+"annotation."
const component=annotation+"VueComponent", prop=annotation+"Prop", emit=annotation+"Emit"
const bind=annotation+"VBind", slot=annotation+"SlotDeclaration"
const imported=annotation+"JsComponent", names=annotation+"SlotNames", schema=annotation+"Slot"
const field=annotation+"SlotProp", expose=annotation+"Expose", optional=annotation+"JsOptional"
const core=prefix+"codegen.ide."
const eventKey=event=>"on"+event.split(/[-:]/).map(s=>s.slice(0,1).toUpperCase()+s.slice(1)).join("")
function type(t) {
  if (!t || t.kind==="unresolved") throw Error("Incomplete component type")
  if (t.kind==="function") return {...t,kind:"lambda",receiver:t.receiver ? type(t.receiver) : null,
    arguments:t.arguments.map(type),returns:type(t.returns)}
  if (t.kind==="class" && t.arguments?.length) return {kind:"generic",nullable:t.nullable,
    raw:{...t,arguments:[],nullable:false},arguments:t.arguments.map(type)}
  return t
}
const classId=c=>c.package ? c.package+"."+c.name : c.name

async function project({classes,calls},{invoke,signal}) {
  const files=[],links=[],exports=[],diagnostics=[],owners=new Map()
  async function check(request,anchors) {
    const data=await invoke(core+"IdeDiagnosticBridge","diagnose",request)
    for (const d of data) diagnostics.push({...d,anchor:anchors[d.anchor]})
  }
  for (const cls of classes) {
    const js=cls.annotations[imported]
    if (!cls.annotations[component] && !js) continue
    const props=[],events=[],origins=Object.create(null),properties=[],methods=[],scoped=[]
    const slots=cls.annotations[names]?.value ?? []
    for(const child of cls.nested ?? []) {
      const spec=child.annotations[schema]
      if (!spec) continue
      if (!child.interface || child.parameters.join(",")!==cls.parameters.join(",") || scoped.some(s=>s.name===spec.name)) {
        diagnostics.push({anchor:child.anchor,code:"SLOT_SCHEMA",severity:"ERROR",
          message:"A scoped slot must be a unique nested interface with the component type parameters"})
        continue
      }
      const fields=child.properties.map(p=>{
        origins["slot:"+spec.name+":"+p.name]=p.anchor
        return {name:p.name,wire:p.annotations[field]?.name || p.name,type:type(p.type)}
      })
      // KSP sorts by Kotlin field name before applying @SlotProp.
      // Keep the editor's initial declaration identical to the disk output.
      fields.sort((a,b)=>a.name<b.name?-1:a.name>b.name?1:0)
      scoped.push({name:spec.name,fields})
    }
    for(const fn of cls.methods ?? []) {
      const spec=fn.annotations[expose]
      if (!spec) continue
      origins[fn.name]=fn.anchor
      methods.push({name:fn.name,wire:spec.name||fn.name,returns:type(fn.returns),variadic:!!spec.variadic,
        arguments:fn.arguments.map(p=>({name:p.name,type:type(p.type),optional:!!p.annotations[optional]}))})
    }
    for(const p of cls.properties) {
      const spec=p.annotations[prop], event=p.annotations[emit], exposed=p.annotations[expose]
      if (exposed) {
        origins[p.name]=p.anchor
        properties.push({name:p.name,wire:exposed.name||p.name,type:type(p.type),mutable:p.mutable})
      }
      if (spec) {
        origins[p.name]=p.anchor
        props.push({name:p.name,wire:spec.name || p.name,type:type(p.type),nullable:p.type.nullable,
          required:!!spec.required,variadic:!!spec.variadic,listener:!!spec.listener,domain:spec.domain ?? []})
        if (!spec.required && p.delegate)
          await check({kind:"prop",name:p.name,required:false,delegate:p.delegate.id,
            arguments:p.delegate.arguments,parameters:p.delegate.parameters},[p.delegate.anchor])
      }
      if (event) {
        if (p.type.kind!=="function") throw Error("Incomplete event signature: "+p.name)
        const name=event.name || p.name
        origins[eventKey(name)]=p.anchor
        events.push({name:p.name,event:name,arguments:p.type.arguments.map(type),variadic:!!event.variadic})
      }
    }
    signal.throwIfAborted()
    const name=cls.annotations[component]?.exportName
    const input={publicValue:!!name,class:{kind:"class",package:cls.package,names:[cls.name],nullable:false},
      visibility:cls.visibility,parameters:cls.parameters,bounds:cls.bounds?.map(group=>group.map(type)),
      instance:js?.hasInstance!==false,slots,scoped,props,events,methods,properties,
      ...(js ? {module:js.module,export:js.exportName || "default"} : {})}
    const virtual=await invoke(core+"IdeCodegenBridge","generateDeclarations",input)
    if(name && virtual.publicType) exports.push({owner:cls.anchor,name,type:virtual.publicType})
    for(const [key,name] of Object.entries(virtual.bindings))
      if (origins[name]!=null) origins[key]=origins[name]
    for(const [scope,members] of Object.entries(virtual.slots))
      for (const [member,source] of Object.entries(members))
        if (origins[source]!=null) origins[scope+"."+member]=origins[source]
    files.push({...virtual,owner:cls.anchor,package:cls.package,origins})
    owners.set(classId(cls),{origins,file:virtual.file,required:props.filter(p=>p.required).map(p=>p.name)})
  }
  for(const c of calls) {
    const local=owners.get(c.id ?? classId(c))
    const owner=local && (!c.declaration || c.declaration===local.file) ? local : undefined
    const args=[], anchors=[c.anchor]
    for(const arg of c.arguments) {
      if (owner && arg.nameAnchor!=null && owner.origins[arg.name]!=null)
        links.push({from:arg.nameAnchor,to:owner.origins[arg.name]})
      const b=arg.annotations?.[bind]
      if (b) {
        anchors.push(arg.anchor)
        args.push({anchor:anchors.length-1,name:arg.name,domain:[],values:[],binding:{
          prop:b.prop,event:b.event,variadic:!!b.variadic,nativeDom:!!b.nativeDom,
          reference:arg.reference,variable:arg.variable,isVal:arg.isVal,
          hasProp:c.parameters.includes(b.prop),hasEventValue:c.parameters.includes(b.event)}})
      }
    }
    if (args.length || owner?.required.length)
      await check({kind:"binding",supplied:c.arguments.map(a=>a.name).filter(Boolean),
        required:owner?.required ?? [],arguments:args},anchors)
    if (c.annotations[slot]) await check({kind:"slot",ownerIsSlot:!!c.ownerAnnotations[slot],
      enclosingResolved:c.parentResolved,parameterType:c.parentParameter,resultType:c.parentResult,
      direct:c.direct,capturesLocal:c.capturesLocal},[c.anchor])
  }
  return {files,links,diagnostics,exports}
}
export default {
  name:"kvue-editor",
  // Both disk and live declarations must belong to the same provider.
  projectExports({files}) {
    return files.filter(f=>f.file.endsWith("KVueGenerated.kt")).flatMap(file=>vueExports(file.read()))
  },
  editor:{version:1,projectionAnnotations:[component,field],annotations:[component,prop,emit,imported,names,schema,field,expose,optional],callAnnotations:[bind,slot],project}
}
