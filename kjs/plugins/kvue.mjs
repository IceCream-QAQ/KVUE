// This plugin knows about KVUE and the public Vue component contract only.
// The original default export remains a Vue object, including across aliases.
export default {
  name:"kvue",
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
      const slots=vue.slots.map(({name,args,optional})=>({
        name:"slot"+name.split(/[-:]/).map(capital).join(""),key:"slot:"+name,optional,
        type:["function","",...args,["kotlin","com.IceCreamQAQ.KVUE.vdom.RenderFun"]]
      }))
      const ref=vue.expose ? [{name:"onExpose",key:"ref",optional:true,
        type:["function","",["nullable","",vue.expose],["void",""]]}] : []
      return {operation:"render",generics:vue.generics,parameters:[...vue.props,...handlers,...ref,...slots]}
    }
  },
  kotlin:`package com.IceCreamQAQ.KVUE.kjs

import com.IceCreamQAQ.KVUE.vdom.RenderGroup
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.knode.ElementNode
import dev.kjs.jsinfer

internal fun render(component: jsinfer, group: RenderGroup, props: dynamic): ElementNode {
    val node = ElementNode(component)
    for (key in js("Object.keys")(props).unsafeCast<Array<String>>()) {
        if (key.startsWith("slot:")) {
            val callback = props[key]
            node.slot(key.removePrefix("slot:")) {
                val block = callback(slotProps).unsafeCast<RenderFun>()
                with(block) { (this@slot as RenderGroup).invoke() }
            }
        } else node.property(key, props[key])
    }
    group.addElement(node)
    return node
}
`
}
