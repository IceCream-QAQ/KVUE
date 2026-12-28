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
        if (params) return ["function","",...params.map(p=>depth===0?readable(p,1):convert(p,depth+1)),convert(call.getReturnType(),depth+1)]
      }
      try { return project(checker,t) }
      catch(error) {
        if (!error.message?.startsWith("Cannot project ")) throw error
        widened.add(checker.typeToString(t))
        return ["unknown",""]
      }
    }
    const fieldType = (p,depth=0)=>{
      const t=read(p)
      const input=v=>(depth===0 ? ctx.projectInput?.(checker,v) : undefined) ?? convert(v,depth)
      if (optional(p) && t.isUnion()) {
        const present=t.types.filter(m=>!(m.flags & ts.TypeFlags.Undefined))
        if (present.length===1) return input(present[0])
        if (!present.some(m=>m.flags & ts.TypeFlags.Null)) return input(checker.getNonNullableType(t))
      }
      return input(t)
    }
    // Preserve both arms of Extract<keyof T, string> | ((x: T) => K).
    // The accessor is required in the second overload so omission is unique.
    function keyOrGetter(p) {
      const t=read(p)
      if (!generic || !t.isUnion()) return
      const arms=t.types.filter(v=>!(v.flags & ts.TypeFlags.Undefined))
      if (arms.length!==2) return
      const key=arms.find(v=>v.aliasSymbol?.name==="Extract" &&
        v.aliasSymbol.declarations?.some(d=>ctx.program.isSourceFileDefaultLibrary(d.getSourceFile())))
      if (!key || !(key.aliasTypeArguments?.[0].flags & ts.TypeFlags.Index) ||
          !(key.aliasTypeArguments?.[1].flags & ts.TypeFlags.String)) return
      const row=key.aliasTypeArguments[0].type
      if (!call.typeParameters.some(t=>t.symbol===row.symbol)) return
      const getter=arms.find(v=>v!==key)
      const calls=getter.getCallSignatures()
      if (calls.length!==1 || calls[0].parameters.length!==1 || read(calls[0].parameters[0]).symbol!==row.symbol) return
      return {key:["keys","",["param",row.symbol.name]],getter:convert(getter)}
    }
    let alternative
    const fields=[]
    // Match the KMP importer: the first declaration owns the Kotlin name.
    // Keep every raw JS key, even when Vue normalizes them to the same prop.
    const usedNames=new Set(["key","ref","content","onExpose"])
    for (const slot of checker.getPropertiesOfType(slots)) {
      if (slot.name!=="_") usedNames.add("slot"+capital(kotlinName(slot.name)))
    }
    for (const call of emits.getCallSignatures()) {
      const tag=call.parameters[0] && read(call.parameters[0])
      if (!tag?.isStringLiteral()) continue
      const key="on"+capital(tag.value)
      if (!props.getProperty(key)) usedNames.add(kotlinName(key))
    }
    for (const p of checker.getPropertiesOfType(props)) {
      if (reserved.has(p.name) || p.name.startsWith("onVnode")) continue
      let name=kotlinName(p.name)
      if (!safe(name)) continue
      while (usedNames.has(name)) name+="Prop"
      usedNames.add(name)
      const pair=alternative?undefined:keyOrGetter(p)
      if (pair) alternative={name,type:pair.getter,optional:false,key:p.name}
      const type=pair?.key ?? fieldType(p)
      if (/^on[A-Z]/.test(name) && type[0]==="function" && type.at(-1)[0]==="dynamic") type[type.length-1]=["void",""]
      // A text input may accept and emit exactly string | number. Inspect
      // the event's original TS domain before general projection widens it.
      let textUpdate=false
      if (p.name==="onUpdate:modelValue") {
        const [fn,...overloads]=checker.getNonNullableType(read(p)).getCallSignatures()
        const args=fn && !overloads.length && parameters(fn.parameters)
        const value=args?.length===1 && args[0]
        textUpdate=!!value && value.isUnion() && value.types.length===2 &&
          value.types.some(t=>t.flags & ts.TypeFlags.String) && value.types.some(t=>t.flags & ts.TypeFlags.Number)
      }
      fields.push({name,key:p.name,optional:optional(p),type,...textUpdate?{textUpdate}:{}})
    }
    const events=[]
    for (const call of emits.getCallSignatures()) {
      const [key,...args]=call.parameters
      const event=key && read(key)
      if (!event?.isStringLiteral() || !event.value || fields.some(p=>p.key==="on"+capital(event.value))) continue
      if (events.some(e=>e.name===event.value)) throw Error("Overloaded Vue event "+record.export+"."+event.value)
      const payload=parameters(args)
      if (!payload) throw Error("Expected fixed event arguments for "+record.export+"."+event.value)
      events.push({name:event.value,args:payload.map(p=>readable(p,1))})
    }
    const scopes=[]
    // A callback receives a value. Its readable fields can be preserved even
    // if a sibling has a recursive or heterogeneous type. Never synthesize
    // write access or merge disjoint branches into a single required shape.
    function readable(scope,depth=0) {
      const shape=convert(scope,depth)
      if (depth>=2 || !["record","unknown"].includes(shape[0]) ||
          scope.getCallSignatures().length || checker.getIndexInfosOfType(scope).length) return shape
      if (shape[0]==="record" && !shape.slice(2).some(p=>p[2]?.[0]==="unknown")) return shape
      const actual=checker.getNonNullableType(scope)
      if (actual!==scope || checker.isArrayType(scope) || scope.isTypeParameter()) return shape
      // The common members of primitive unions (e.g. string | number)
      // describe boxed prototypes. They are not fields of a Vue payload.
      const scalar=ts.TypeFlags.StringLike | ts.TypeFlags.NumberLike | ts.TypeFlags.BooleanLike |
        ts.TypeFlags.ESSymbolLike | ts.TypeFlags.BigIntLike
      if ((scope.isUnion()?scope.types:[scope]).some(t=>t.flags & scalar)) return shape
      const fields=checker.getPropertiesOfType(scope).filter(f=>safe(f.name) && !f.name.startsWith("__") &&
        f.declarations?.some(d=>!ctx.program.isSourceFileDefaultLibrary(d.getSourceFile())))
      if (!fields.length || fields.length>48) return shape
      return ["record","",...fields.map(f=>[optional(f)?"val?":"val",f.name,
        depth===0 && !optional(f) ? readable(read(f),depth+1) : fieldType(f,depth+1)])]
    }
    for (const p of checker.getPropertiesOfType(slots)) {
      if (!safe(kotlinName(p.name)) || p.name==="_") continue
      const calls=checker.getNonNullableType(read(p)).getCallSignatures()
      if (!calls.length) continue
      if (calls.length!==1 || calls[0].parameters.length>1) throw Error("Expected one slot scope for "+record.export+"."+p.name)
      scopes.push({name:p.name,optional:optional(p),args:calls[0].parameters.map(arg=>readable(read(arg)))})
    }
    const methods=[]
    const exposed=generic ? scope.getProperty("expose") : undefined
    const signature=exposed && checker.getNonNullableType(read(exposed)).getCallSignatures()[0]
    const instance=signature?.parameters.length===1 ? read(signature.parameters[0]) : component
    for (const p of instance?.getProperties() ?? []) {
      if (!safe(p.name) || props.getProperty(p.name) || p.name.startsWith("_")) continue
      const value=read(p)
      if (value.getCallSignatures().length===1) methods.push(["val",p.name,convert(value)])
      else if (p.declarations?.length && !value.getCallSignatures().length) {
        const writable=p.declarations.some(d=>ts.isSetAccessorDeclaration(d) ||
          (ts.isPropertySignature(d) || ts.isPropertyDeclaration(d)) &&
          !(ts.getCombinedModifierFlags(d)&ts.ModifierFlags.Readonly))
        methods.push([(writable?"var":"val")+(optional(p)?"?":""),p.name,fieldType(p)])
      }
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
    if (alternative) {
      const variants=[complete(common),complete({...common,props:fields.map(p=>p.name===alternative.name?alternative:p)})]
      return {valueType:["record",""],metadata:{vue:variants[0],variants}}
    }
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
