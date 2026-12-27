// The host has already resolved the actual package entry and any re-exports.
// Inspect its public instance type only. Never import a component to inspect it.
const capital = name => name[0].toUpperCase()+name.slice(1)
const kotlinName = key => key.replace(/[-:](\w)/g,(_,c)=>c.toUpperCase())
const safe = name => /^[A-Za-z_]\w*$/.test(name)
const reserved = new Set(["key","ref","ref_for","ref_key","class","style","__vInternal","__v_isVNode"])
const dom = new Map(["Event","MouseEvent","KeyboardEvent","FocusEvent","InputEvent"]
  .map(name=>[name,"org.w3c.dom.events."+name]))
dom.set("PointerEvent","org.w3c.dom.pointerevents.PointerEvent")

export default {
  name:"vue-npm",
  loadExport(record,ctx) {
    const {ts,checker,type,declaration,project}=ctx
    const read = field => checker.getTypeOfSymbolAtLocation(field,declaration)
    const component = type.getConstructSignatures().map(s=>s.getReturnType()).find(t=>
      t.getProperty("$props") && t.getProperty("$emit") && t.getProperty("$slots"))
    if (!component) return
    const props=read(component.getProperty("$props"))
    const slots=read(component.getProperty("$slots"))
    const emits=read(component.getProperty("$emit"))
    const optional=p=>!!(p.flags & ts.SymbolFlags.Optional)
    // DOM callbacks often refer to recursive graphs. Use the platform type
    // only for symbols from lib.dom, never a component's namesake interface.
    const widened=new Set()
    function parameters(args) {
      const values=[]
      for (const arg of args) {
        if (optional(arg)) return
        const t=read(arg)
        if (!arg.valueDeclaration?.dotDotDotToken) values.push(t)
        else if (checker.isTupleType(t) && t.target.elementFlags.every(f=>f===ts.ElementFlags.Required))
          values.push(...checker.getTypeArguments(t))
        else return
      }
      return values
    }
    function convert(t,depth=0) {
      const name=t.symbol?.name
      if (dom.has(name) && t.symbol.declarations?.some(d=>ctx.program.isSourceFileDefaultLibrary(d.getSourceFile())))
        return ["kotlin",dom.get(name)]
      if (t.isUnion() && t.types.every(m=>m.flags & ts.TypeFlags.StringLike ||
          m.isIntersection() && m.types.some(p=>p.flags & ts.TypeFlags.String))) return ["string",""]
      const calls=t.getCallSignatures()
      if (depth<3 && calls.length===1 && !calls[0].typeParameters?.length) {
        const call=calls[0]
        const params=parameters(call.parameters)
        if (params) return ["function","",...params.map(p=>convert(p,depth+1)),convert(call.getReturnType(),depth+1)]
      }
      try { return project(checker,t) }
      catch(error) {
        if (!error.message?.startsWith("Cannot project ")) throw error
        widened.add(checker.typeToString(t))
        return ["unknown",""]
      }
    }
    const fieldType = p=>{
      const t=read(p)
      if (optional(p) && t.isUnion()) {
        const present=t.types.filter(m=>!(m.flags & ts.TypeFlags.Undefined))
        if (present.length===1) return convert(present[0])
        if (!present.some(m=>m.flags & ts.TypeFlags.Null)) return convert(checker.getNonNullableType(t))
      }
      return convert(t)
    }
    const fields=[]
    for (const p of checker.getPropertiesOfType(props)) {
      if (reserved.has(p.name) || p.name.startsWith("onVnode")) continue
      const name=kotlinName(p.name)
      if (!safe(name)) continue
      const type=fieldType(p)
      if (/^on[A-Z]/.test(name) && type[0]==="function" && type.at(-1)[0]==="dynamic") type[type.length-1]=["void",""]
      fields.push({name,key:p.name,optional:optional(p),type})
    }
    const events=[]
    for (const call of emits.getCallSignatures()) {
      const [key,...args]=call.parameters
      const event=key && read(key)
      if (!event?.isStringLiteral() || !event.value || fields.some(p=>p.key==="on"+capital(event.value))) continue
      if (events.some(e=>e.name===event.value)) throw Error("Overloaded Vue event "+record.export+"."+event.value)
      const payload=parameters(args)
      if (!payload) throw Error("Expected fixed event arguments for "+record.export+"."+event.value)
      events.push({name:event.value,args:payload.map(p=>convert(p))})
    }
    const scopes=[]
    for (const p of checker.getPropertiesOfType(slots)) {
      if (!safe(kotlinName(p.name)) || p.name==="_") continue
      const calls=checker.getNonNullableType(read(p)).getCallSignatures()
      if (!calls.length) continue
      if (calls.length!==1 || calls[0].parameters.length>1) throw Error("Expected one slot scope for "+record.export+"."+p.name)
      scopes.push({name:p.name,optional:optional(p),args:calls[0].parameters.map(arg=>convert(read(arg)))})
    }
    const methods=[]
    for (const p of component.getProperties()) {
      if (!safe(p.name) || props.getProperty(p.name) || p.name.startsWith("_")) continue
      const method=read(p)
      if (method.getCallSignatures().length===1) methods.push(["val",p.name,convert(method)])
    }
    const expose=methods.length?["record","",...methods]:undefined
    return {valueType:["record",""],metadata:{vue:{props:fields,events,slots:scopes,expose,generics:[],widened:[...widened]}}}
  }
}
