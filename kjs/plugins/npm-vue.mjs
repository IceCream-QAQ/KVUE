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
    // Generic SFC declarations carry their scoped contract on the call
    // result. Keep the original type parameter symbols until projection.
    const call=type.getCallSignatures().find(s=>s.typeParameters?.length && s.getReturnType().getProperty("__ctx"))
    const scope=call && checker.getNonNullableType(read(call.getReturnType().getProperty("__ctx")))
    const generic=scope?.getProperty("slots") && scope.getProperty("emit") && scope.getProperty("props") &&
      (!component || !call.typeParameters.some(t=>{
        const bound=t.getConstraint()
        return bound && (checker.isArrayType(bound) || bound.isUnion() && !(bound.flags & ts.TypeFlags.Boolean))
      }))
    if (!component && !generic) return
    const field=(key)=>read(generic?scope.getProperty(key):component.getProperty("$"+key))
    const props=field("props")
    const slots=field("slots")
    const emits=field("emit")
    const optional=p=>!!(p.flags & ts.SymbolFlags.Optional)
    // DOM callbacks often refer to recursive graphs. Use the platform type
    // only for symbols from lib.dom, never a component's namesake interface.
    const widened=new Set()
    const switches=new Set()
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
      if (generic && depth<4 && t.flags & ts.TypeFlags.Conditional && t.checkType.isTypeParameter() &&
          call.typeParameters.some(p=>p.symbol===t.checkType.symbol) &&
          t.extendsType.flags & ts.TypeFlags.BooleanLiteral && checker.typeToString(t.extendsType)==="true") {
        const key=t.checkType.symbol.name
        const node=t.root.node
        switches.add(key)
        return ["conditional",key,convert(checker.getTypeFromTypeNode(node.trueType),depth+1),
          convert(checker.getTypeFromTypeNode(node.falseType),depth+1)]
      }
      if (depth<4 && checker.isArrayType(t)) return [t.symbol.name==="ReadonlyArray"?"readonlyArray":"array","",
        convert(checker.getTypeArguments(t)[0],depth+1)]
      const name=t.symbol?.name
      if (dom.has(name) && t.symbol.declarations?.some(d=>ctx.program.isSourceFileDefaultLibrary(d.getSourceFile())))
        return ["kotlin",dom.get(name)]
      if (t.isUnion() && t.types.some(m=>m.isIntersection()) && t.types.every(m=>m.flags & ts.TypeFlags.StringLike ||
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
    function slotArgument(p) {
      const scope=read(p)
      const shape=convert(scope)
      if (shape[0]!=="unknown" || !scope.getProperties().length || scope.isUnion() ||
          checker.getIndexInfosOfType(scope).length || scope.getCallSignatures().length) return shape
      // A complex column descriptor must not erase the independent row field.
      const fields=scope.getProperties().filter(f=>safe(f.name))
      return ["record","",...fields.map(f=>[optional(f)?"val?":"val",f.name,fieldType(f)])]
    }
    for (const p of checker.getPropertiesOfType(slots)) {
      if (!safe(kotlinName(p.name)) || p.name==="_") continue
      const calls=checker.getNonNullableType(read(p)).getCallSignatures()
      if (!calls.length) continue
      if (calls.length!==1 || calls[0].parameters.length>1) throw Error("Expected one slot scope for "+record.export+"."+p.name)
      scopes.push({name:p.name,optional:optional(p),args:calls[0].parameters.map(slotArgument)})
    }
    const methods=[]
    for (const p of component?.getProperties() ?? []) {
      if (!safe(p.name) || props.getProperty(p.name) || p.name.startsWith("_")) continue
      const method=read(p)
      if (method.getCallSignatures().length===1) methods.push(["val",p.name,convert(method)])
    }
    const expose=methods.length?["record","",...methods]:undefined
    const common={props:fields,events,slots:scopes,expose}
    if (switches.size===1) {
      const [flag]=switches
      if (fields.some(p=>p.type[0]==="param" && p.type[1]===flag)) {
        const variants=[false,true].map(active=>{
          function select(t) {
            if (t[0]==="conditional" && t[1]===flag) return select(t[active?2:3])
            if (t[0]==="param" && t[1]===flag) return ["bool",String(active)]
            return [t[0],t[1],...t.slice(2).map(select)]
          }
          const args=item=>({...item,args:item.args.map(select)})
          const props=fields.map(p=>({...p,type:select(p.type)}))
          return complete({props,slots:scopes.map(args),events:events.map(args),expose:expose&&select(expose)})
        })
        return {valueType:["record",""],metadata:{vue:variants[0],variants}}
      }
    }
    if (switches.size) throw Error("Expected one boolean discriminant for "+record.export)
    return {valueType:["record",""],metadata:{vue:complete(common)}}

    function complete({props,events,slots,expose}) {
      const used=new Set()
      function collect(type) {
        if (type[0]==="param") used.add(type[1])
        type.slice(2).forEach(collect)
      }
      for (const p of props) collect(p.type)
      for (const item of [...events,...slots]) item.args.forEach(collect)
      if (expose) collect(expose)
      const generics=(generic?call.typeParameters:[]).filter(t=>used.has(t.symbol.name)).map(t=>{
        const constraint=t.getConstraint()
        return {name:t.symbol.name,bound:constraint ? convert(constraint) : undefined}
      })
      return {props,events,slots,expose,generics,widened:[...widened]}
    }
  }
}
