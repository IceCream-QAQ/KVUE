import { statSync } from "node:fs"
import { join } from "node:path"
import { parse } from "@vue/compiler-sfc"

// Read type declarations only. @vitejs/plugin-vue still owns the executable
// component, template, styles and HMR. No SFC code runs during discovery.
export default {
  name:"vue-sfc",
  resolveId({specifier,roots,resolved}) {
    if (!specifier.endsWith(".vue")) return
    if (resolved) return resolved
    const matches = roots.map(root=>join(root,specifier)).filter(f=>statSync(f,{throwIfNoEntry:false})?.isFile())
    if (matches.length!==1) throw Error("Missing or ambiguous Vue component "+specifier)
    return matches[0]
  },
  load({file,source,ts,options,project,watchFile}) {
    const {descriptor,errors} = parse(source,{filename:file})
    const setup = descriptor.scriptSetup
    if (["kotlin","kjs"].includes((setup ?? descriptor.script)?.lang)) {
      // The Vite front end parses and type-checks Kotlin expressions. These
      // components have no declared public props, events, slots or exposes yet.
      const parsed = parse(source,{filename:file,templateParseOptions:{prefixIdentifiers:false}})
      if (parsed.errors.length) throw parsed.errors[0]
      return {exports:{default:{metadata:{vue:{props:[],events:[],slots:[],generics:[]}}}}}
    }
    if (errors.length) throw errors[0]
    if (setup?.lang!=="ts") throw Error("Expected <script setup lang=\"ts\"> in "+file)
    const path = file+".ts"
    const script = ts.createSourceFile(path,setup.content,ts.ScriptTarget.Latest,true)
    const contracts = new Map(), lines = [], models=[]
    const generic=setup.attrs.generic ? "<"+setup.attrs.generic+">" : ""
    const exposeNames=new Set()
    for (const stmt of script.statements) {
      if (ts.isExpressionStatement(stmt) && ts.isCallExpression(stmt.expression) &&
          stmt.expression.expression.getText()==="defineExpose" && !stmt.expression.typeArguments) {
        const target=stmt.expression.arguments[0]
        if(!target || !ts.isObjectLiteralExpression(target)) throw Error("Expected an object for defineExpose in "+file)
        for(const p of target.properties) {
          if(ts.isShorthandPropertyAssignment(p)) exposeNames.add(p.name.text)
          if(ts.isPropertyAssignment(p) && ts.isIdentifier(p.initializer)) exposeNames.add(p.initializer.text)
        }
      }
    }
    for (const stmt of script.statements) {
      if(ts.isFunctionDeclaration(stmt) && exposeNames.has(stmt.name?.text) ||
          ts.isVariableStatement(stmt) && stmt.declarationList.declarations.some(d=>exposeNames.has(d.name.getText())))
        lines.push(stmt.getText())
      if (ts.isInterfaceDeclaration(stmt) || ts.isTypeAliasDeclaration(stmt) || ts.isImportDeclaration(stmt))
        lines.push(stmt.getText())
      if (ts.isVariableStatement(stmt)) for (const d of stmt.declarationList.declarations) {
        if (d.initializer) inspect(d.initializer)
      }
      if (ts.isExpressionStatement(stmt)) inspect(stmt.expression)
    }
    function inspect(expr) {
      if (!ts.isCallExpression(expr)) return
      const macro = expr.expression.getText()
      if (macro==="withDefaults") return inspect(expr.arguments[0])
      if (macro==="defineExpose" && !expr.typeArguments) {
        lines.push("const __kjs_exposed="+expr.arguments[0].getText())
        contracts.set(macro,"typeof __kjs_exposed")
        return
      }
      if (macro==="defineModel") {
        const [first,second]=expr.arguments
        const name=first && ts.isStringLiteral(first) ? first.text : "modelValue"
        const options=name==="modelValue" && first && !ts.isStringLiteral(first)?first:second
        if (!/^[A-Za-z_]\w*$/.test(name) || !expr.typeArguments?.length || models.some(m=>m.name===name))
          throw Error("Expected a typed, uniquely named defineModel in "+file)
        const required=options?.properties?.some(p=>p.name?.getText()==="required" && p.initializer?.kind===ts.SyntaxKind.TrueKeyword)
        models.push({name,optional:!required})
        contracts.set("model_"+name,expr.typeArguments[0].getText())
        return
      }
      if (!["defineProps","defineEmits","defineSlots","defineExpose"].includes(macro)) return
      if (expr.typeArguments?.length!==1 || contracts.has(macro))
        throw Error("Expected a single typed "+macro+" in "+file)
      contracts.set(macro,expr.typeArguments[0].getText())
    }
    for (const [macro,type] of contracts) lines.push("export type __kjs_"+macro+generic+" = "+type)
    if(generic) lines.push("export type __kjs_constraints"+generic+" = unknown")
    const opts = {...options,noEmit:true,rootDir:undefined,noUnusedLocals:false,noUnusedParameters:false}
    const host = ts.createCompilerHost(opts), read = host.getSourceFile
    const entry = ts.createSourceFile(path,lines.join("\n"),ts.ScriptTarget.Latest,true)
    host.getSourceFile = (id,...rest)=>id===path ? entry : read(id,...rest)
    const program = ts.createProgram([path],opts,host)
    const issues = [...program.getSyntacticDiagnostics(entry),...program.getSemanticDiagnostics(entry)]
    if (issues.length) throw Error(file+" "+issues.map(d=>ts.flattenDiagnosticMessageText(d.messageText," ")).join("\n"))
    for (const f of program.getSourceFiles()) if (f!==entry && !program.isSourceFileDefaultLibrary(f)) watchFile(f.fileName)
    const checker = program.getTypeChecker()
    const contract=macro=>entry.statements.find(s=>s.name?.text==="__kjs_"+macro)
    const generics=(contract("constraints")?.typeParameters ?? []).map(p=>({
      name:p.name.text,bound:p.constraint ? project(checker,checker.getTypeAtLocation(p.constraint)) : undefined
    }))
    function convert(type) {
      if (type.flags & ts.TypeFlags.TypeParameter) return ["param",type.symbol.name]
      if (checker.isArrayType(type))
        return [type.symbol.name==="ReadonlyArray"?"readonlyArray":"array","",convert(checker.getTypeArguments(type)[0])]
      return project(checker,type)
    }
    const properties = macro=>{
      const alias = contract(macro)
      if (!alias) return []
      const type = checker.getTypeAtLocation(alias)
      if (type.isUnion() || type.getCallSignatures().length || checker.getIndexInfosOfType(type).length)
        throw Error("Expected a finite property map in "+macro+" of "+file)
      return checker.getPropertiesOfType(type)
    }
    const props = properties("defineProps").map(prop=>{
      const optional = !!(prop.flags & ts.SymbolFlags.Optional)
      let type = checker.getTypeOfSymbolAtLocation(prop,entry)
      if (optional && type.isUnion()) {
        const present=type.types.filter(t=>!(t.flags & ts.TypeFlags.Undefined))
        if (present.length===1) type=present[0]
        else if (!present.some(t=>t.flags & ts.TypeFlags.Null)) type=checker.getNonNullableType(type)
      }
      return {name:prop.name,key:prop.name,optional,type:convert(type)}
    })
    // Vue accepts both an event tuple map and overloaded call signatures.
    // Require one literal name per fixed payload so K2 never guesses an overload.
    const emits=contract("defineEmits")
    const calls=emits ? checker.getTypeAtLocation(emits).getCallSignatures() : []
    const events = calls.length ? calls.map(call=>{
      const [key,...payload]=call.getParameters()
      const name=key && checker.getTypeOfSymbolAtLocation(key,entry)
      if (!name?.isStringLiteral() || call.typeParameters?.length || payload.some(p=>
          p.flags & ts.SymbolFlags.Optional || p.valueDeclaration?.dotDotDotToken))
        throw Error("Expected a literal event and fixed payload in "+file)
      return {name:name.value,args:payload.map(p=>convert(checker.getTypeOfSymbolAtLocation(p,entry)))}
    }) : properties("defineEmits").map(event=>{
      const type = checker.getTypeOfSymbolAtLocation(event,entry)
      if (!checker.isTupleType(type) || type.target.hasRestElement || type.target.minLength!==type.target.fixedLength)
        throw Error("Expected a fixed event tuple for "+event.name)
      return {name:event.name,args:checker.getTypeArguments(type).map(convert)}
    })
    for(const model of models) {
      const type=convert(checker.getTypeAtLocation(contract("model_"+model.name)))
      props.push({...model,key:model.name,type})
      events.push({name:"update:"+model.name,args:[type]})
    }
    if (new Set(events.map(e=>e.name)).size !== events.length)
      throw Error("Repeated event declaration in "+file)
    const slots=properties("defineSlots").map(slot=>{
      const type=checker.getNonNullableType(checker.getTypeOfSymbolAtLocation(slot,entry))
      const calls=type.getCallSignatures()
      if(calls.length!==1 || calls[0].parameters.length>1) throw Error("Expected a single slot scope for "+slot.name)
      const args=calls[0].parameters.map(p=>convert(checker.getTypeOfSymbolAtLocation(p,entry)))
      return {name:slot.name,optional:!!(slot.flags & ts.SymbolFlags.Optional),args}
    })
    const exposed=contract("defineExpose")
    const expose=exposed ? convert(checker.getTypeAtLocation(exposed)) : undefined
    return {exports:{default:{metadata:{vue:{props,events,slots,expose,generics}}}}}
  }
}
