// Host-side facts for the *original* buffer. Both modes call the same Kotlin/JS
// rules before any K2 entry point or binding rewrite. Never evaluate user code.
import { diagnoseKvueCall, diagnoseKvueProp, diagnoseKvueSlot } from '../../examples/build/playground/diagnostics.mjs'
import { tokenize, diagnostic } from './expression.mjs'
import { infoFor } from './layout.mjs'
import { createSession } from './incremental.mjs'

const identifier = /^[A-Za-z_]\w*$/
const simpleTypes = new Set(['Boolean','String','Int','Double','Float','Long','Short','Byte','Number','Any'])
const numeric = new Set(['Int','Double','Float','Short','Byte','Long'])
const closes = new Map([['(',')'],['{','}'],['[',']']])

function pairsOf(tokens) {
  const stack=[], pairs=new Map()
  for (const [i,t] of tokens.entries()) {
    if (closes.has(t.value)) stack.push(i)
    else if ([')',']','}'].includes(t.value)) {
      const start=stack.pop()
      if (start!=null && closes.get(tokens[start].value)===t.value) {
        pairs.set(start,i)
        pairs.set(i,start)
      }
    }
  }
  return pairs
}

// Only derive relations we can prove for built-in types. Null tells the shared
// rules to leave an unresolved receiver, type alias or generic argument alone.
function assignable(from,to) {
  if (!from || !to) return null
  const source=from.replace(/\?$/,''), target=to.replace(/\?$/,'')
  if (!simpleTypes.has(source) || !simpleTypes.has(target)) return null
  if (from.endsWith('?') && !to.endsWith('?')) return false
  return target==='Any' || source===target || (target==='Number' && numeric.has(source))
}

function literal(token) {
  if (!token) return null
  if (token==='true'||token==='false') return {type:'Boolean'}
  if (/^\d+$/.test(token)) return {type:'Int'}
  if (/^\d+\.\d+$/.test(token)) return {type:'Double'}
  if (token.startsWith('"') && !token.includes('$')) {
    try { return {type:'String', constant:JSON.parse(token)} } catch { return null }
  }
  return null
}

function issueFor(code,issue,anchor) {
  const message=issue.code==='JS_DOMAIN'?issue.message.replace('one of ,','one of "",'):issue.message
  const err=diagnostic(code,anchor.at,message,anchor.value.length,issue.severity==='WARNING')
  return Object.assign(err,{code:issue.code,severity:issue.severity})
}

export function kvueIssues(code) {
  const tokens=tokenize(code,true).filter(t=>!/^\/[/*]/.test(t.value))
  const word=i=>tokens[i]?.value
  const pairs=pairsOf(tokens)
  const issues=[], scopes=[{locals:new Map()}], bodies=new Map(), custom=new Set()
  const scope=()=>scopes[scopes.length-1]
  const lookup=name=>{
    for(let i=scopes.length-1;i>=0;i--) if(scopes[i].locals.has(name)) return scopes[i].locals.get(name)
  }

  // Split only at the current depth, keeping lambdas and nested calls intact.
  function ranges(open) {
    const end=pairs.get(open), parts=[]
    let start=open+1
    for(let i=start;i<end;i++) {
      if(closes.has(word(i))) {
        const close=pairs.get(i)
        if(close==null || close>=end) return []
        i=close
      } else if(word(i)===',') {
        if(i>start) parts.push([start,i])
        start=i+1
      }
    }
    if(start<end) parts.push([start,end])
    return parts
  }

  // Read only the small expression grammar understood by values(). Never
  // mistake the first token of a larger expression for its entire result.
  function valueEnd(start,depth=0) {
    if(depth>64 || start>=tokens.length) return -1
    const head=word(start)
    if(head==='if' && pairs.has(start+1)) {
      const other=valueEnd(pairs.get(start+1)+1,depth+1)
      return word(other)==='else'?valueEnd(other+1,depth+1):-1
    }
    if(head==='when') {
      const body=word(start+1)==='('?pairs.get(start+1)+1:start+1
      return word(body)==='{' && pairs.has(body)?pairs.get(body)+1:-1
    }
    if(pairs.has(start)) return pairs.get(start)+1
    if(word(start+1)==='(' && pairs.has(start+1)) return pairs.get(start+1)+1
    return start+1
  }
  const boundary=end=>end>0 && (!word(end)||[';',',','}'].includes(word(end))||
    code.slice(tokens[end-1].at,tokens[end].at).includes('\n'))

  function declare(i) {
    const name=word(i+1)
    if(!identifier.test(name??'')) return
    let j=i+2, type
    if(word(j)===':') {
      if(simpleTypes.has(word(j+1))) type=word(j+1)+(word(j+2)==='?'?'?':'')
      j+=word(j+2)==='?'?3:2
    }
    const isVal=word(i)==='val'
    let leaves
    if(isVal && word(j)==='=') {
      const end=valueEnd(j+1)
      if(boundary(end)) {
        // Capture at declaration time, before a nested scope can shadow a name.
        const facts=values(j+1,end)
        if(facts.length) leaves=[...new Set(facts)]
      }
    }
    if(!type && (word(j)==='='||word(j)==='by')) {
      j++
      if(['ref','shallowRef'].includes(word(j))) {
        j++
        if(word(j)==='<' && simpleTypes.has(word(j+1))) type=word(j+1)+(word(j+2)==='?'?'?':'')
        if(word(j)==='(' && pairs.get(j)===j+2) type=literal(word(j+1))?.type
      } else if(boundary(j+1)) {
        type=literal(word(j))?.type
      }
    }
    scope().locals.set(name,{type,isVal,leaves})
  }

  function values(start,end) {
    while (['(','{'].includes(word(start)) && pairs.get(start)===end-1) { start++; end-- }
    if (word(start)==='provided' && pairs.get(start+1)===end-1) return values(start+2,end-1)
    if (word(start)==='if' && pairs.has(start+1)) {
      const yes=pairs.get(start+1)+1
      const other=valueEnd(yes)
      if(other<end && word(other)==='else') return [...values(yes,other),...values(other+1,end)]
    }
    if(word(start)==='when') {
      const body=word(start+1)==='('?pairs.get(start+1)+1:start+1
      if(word(body)!=='{' || pairs.get(body)!==end-1) return []
      const leaves=[]
      for(let j=body+1;j<end-1;j++) {
        if(pairs.has(j)) { j=pairs.get(j); continue }
        if(word(j)!=='->') continue
        const next=valueEnd(j+1)
        if(next<0 || next>=end || !boundary(next)) return []
        leaves.push(...values(j+1,next))
        j=next-1
      }
      return leaves
    }
    if(end-start!==1) return []
    // Keep explicit null distinct from an unknown String? initializer.
    if(word(start)==='null') return [{type:'kotlin.Nothing',constant:null}]
    const item=literal(word(start))??lookup(word(start))
    if(item?.leaves) return item.leaves
    return item?.type ? [{type:'kotlin.'+item.type.replace(/\?$/,''),constant:item.constant??null}] : []
  }

  function bindingFacts(binding,start,end) {
    while(word(start)==='(' && pairs.get(start)===end-1) { start++; end-- }
    const name=word(start), simple=end===start+1 && identifier.test(name??'')
    const local=simple?lookup(name):null
    const qualified=word(end-2)==='.' && identifier.test(word(end-1)??'') && word(end-3)!=='?'
    return {...binding,reference:(simple && !['true','false','null'].includes(name))||qualified,
      variable:local?name:null,isVal:local?.isVal??null,setterVisible:null,
      booleanTarget:local?.type==='Boolean',
      acceptsEvent:assignable(binding.type,local?.type), acceptsNullableAny:assignable('Any?',local?.type)}
  }

  function checkCall(index,spec) {
    const supplied=[], args=[], anchors=[tokens[index]]
    let positional=false
    const parts=word(index+1)==='('?ranges(index+1):[]
    if (spec.textContent && parts.length) {
      const [start,end]=parts[0]
      // A positional Map is also legal in the block overload. Only claim
      // the first argument for text if its type is known.
      const first=word(start)
      const stringArg=word(start+1)!=='=' && end===start+1 &&
        (first.startsWith('"') || lookup(first)?.type==='String')
      const named=parts.find(([i])=>word(i)==='content' && word(i+1)==='=')
      const body=pairs.get(index+1)+1
      const conflict=stringArg && named ? named[0] : (stringArg || named) && word(body)==='{' ? body : null
      if (conflict!=null) {
        const anchor=tokens[conflict]
        issues.push(diagnostic(code,anchor.at,'文本和内容块只能提供一次，请勿重复传入 content',anchor.value.length))
      }
    }
    for(const [start,end] of parts) {
      if(word(start+1)!=='=') { positional=true; continue }
      if(start+2>=end) return
      const key=word(start), at=start+2
      supplied.push(key)
      const b=Object.hasOwn(spec.bindings,key)?spec.bindings[key]:null
      const domain=spec.domains?.[b?.prop??key]
      if (!b && !Array.isArray(domain)) continue
      const anchor=anchors.push(tokens[at])-1
      args.push({anchor,name:key,domain:domain??[],values:domain?values(at,end):[],
        binding:b?bindingFacts(b,at,end):null})
    }
    const required=positional?[]:(spec.required??[])
    if(!args.length&&!required.length) return
    for(const issue of diagnoseKvueCall(supplied,required,args)) {
      issues.push(issueFor(code,issue,anchors[issue.anchor]))
    }
  }

  function checkProp(i) {
    let j=i+2, required=false
    if(word(j)==='(') {
      if(!pairs.has(j)) return
      for(const [start,end] of ranges(j)) {
        if(word(start)==='required' || word(start+1)!=='=') {
          if(!['true','false'].includes(word(end-1))) return
          required=word(end-1)==='true'
        }
      }
      j=pairs.get(j)+1
    }
    while(['private','public','internal','protected','override','open'].includes(word(j))) j++
    if(!['val','var'].includes(word(j)) || !identifier.test(word(j+1)??'')) return
    let op=j+2
    if(word(op)===':') while(op<tokens.length && !['by','=',';','{','}','val','var'].includes(word(op))) op++
    if(!['by','='].includes(word(op))) return
    const delegate=op+1, property=word(delegate)==='property'
    let open=delegate+1
    if(word(open)==='<') while(open<tokens.length && !['(',';','{','}'].includes(word(open))) open++
    if (property && (word(open)!=='(' || !pairs.has(open))) return
    const issue=diagnoseKvueProp(word(j+1),required,word(j)==='val',word(op)==='by',property,
      property?pairs.get(open)-open-1:0)
    if(issue) issues.push(issueFor(code,issue,tokens[issue.code==='OPTIONAL_PROP_DEFAULT'?delegate:j+1]))
  }

  function checkSlot(i,body) {
    // Outside component content, slot() can be a valid outlet.
    const owner=scopes.findLast(s=>s.component)
    if(!owner||!pairs.has(body)) return
    const prev=word(i)==='slot'?i-1:i-3
    const conditional=word(prev)==='else'||(word(prev)===')'&&['if','for','while'].includes(word(pairs.get(prev)-1)))
    const direct=scope()===owner&&!conditional
    const locals=new Set()
    let captures=false
    for(let j=body+1;j<pairs.get(body);j++) {
      const name=word(j)
      if(['var','val'].includes(word(j-1))||word(j+1)==='->') locals.add(name)
      if(word(j-1)!=='.' && owner.locals.has(name) && !locals.has(name)) captures=true
      if(name.startsWith('"')) {
        for(const [,variable] of name.matchAll(/(?<!\\)\$\{?([A-Za-z_]\w*)/g)) {
          if(owner.locals.has(variable) && !locals.has(variable)) captures=true
        }
      }
    }
    const issue=diagnoseKvueSlot(direct,captures)
    if(issue) issues.push(issueFor(code,issue,tokens[i]))
  }

  // Avoid interpreting locally declared Kotlin functions as generated components.
  for(let i=0;i<tokens.length;i++) {
    if(word(i)==='fun') {
      let open=i+1
      while(open<tokens.length && !['(','{','}','=',';'].includes(word(open))) open++
      if(word(open)!=='(' || !pairs.has(open)) continue
      custom.add(word(open-1))
      const body=pairs.get(open)+1
      if(word(body)==='{') {
        const locals=new Map()
        for(const [start] of ranges(open)) {
          if(word(start+1)!==':') continue
          const t=word(start+2)
          locals.set(word(start),{isVal:true,type:simpleTypes.has(t)?t+(word(start+3)==='?'?'?':''):null})
        }
        bodies.set(body,{locals})
      }
    }
    if(word(i)==='class' && word(i+2)===':' && word(i+3)==='Component' && pairs.has(i+4)) {
      bodies.set(pairs.get(i+4)+1,{native:true})
    }
  }
  for(let i=0;i<tokens.length;i++) {
    const name=word(i)
    if(name==='{') {
      scopes.push({locals:new Map(),...bodies.get(i)})
      continue
    }
    if(name==='}') { if(scopes.length>1) scopes.pop(); continue }
    if(name==='val'||name==='var') declare(i)
    if(name==='->' && identifier.test(word(i-1)??'')) scope().locals.set(word(i-1),{isVal:true})
    if(name==='@' && word(i+1)==='Prop' && scope().native) checkProp(i)
    const hasArgs=word(i+1)==='('
    const body=hasArgs?pairs.get(i+1)+1:i+1
    if((name==='slot'||(word(i-2)==='slots'&&word(i-1)==='.')) && word(body)==='{') checkSlot(i,body)
    const spec=infoFor(name)
    if(!spec || custom.has(name) || word(i-1)==='.' || word(i-1)==='fun') continue
    if((hasArgs && pairs.has(i+1)) || (!hasArgs && word(body)==='{' && spec.required?.length)) checkCall(i,spec)
    if(spec.component && word(body)==='{') bodies.set(body,{component:true})
  }
  return issues.sort((a,b)=>a.offset-b.offset)
}

export function createLiveDiagnostics() {
  const simulate=createSession()
  let last
  return (source,mode)=>{
    if(last?.source===source && last.mode===mode) return last.issues
    const issues=kvueIssues(source)
    if(!issues.length && mode==='js') {
      const syntax=simulate.diagnose(source)
      if(syntax) issues.push(syntax)
    }
    last={source,mode,issues}
    return issues
  }
}
