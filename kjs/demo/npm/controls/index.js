import {h} from "vue"
function wire(id) {
  return {inheritAttrs:false,emits:["click"],render(){
    const raw=this.$.vnode.props
    return h("output",{id,"aria-label":this.$attrs["aria-label"]},
      [raw.ariaLabel,raw["aria-label"],raw.content,raw.contentProp,raw.slotDefault,raw["on-click"]].join("|"))
  }}
}
export const CamelFirst=wire("camel")
export const DashFirst=wire("dash")
export const Action={
  props:["label","disabled"],emits:["click"],
  render(){ return h("button",{disabled:this.disabled,onClick:()=>this.$emit("click",this.label)},
    [this.label,this.$slots.default?.()]) }
}
export const Field={
  props:["modelValue"],emits:["update:modelValue"],
  methods:{focus(){this.$el.focus()}},
  render(){return h("input",{value:this.modelValue,onInput:e=>this.$emit("update:modelValue",e.target.value)})}
}
export const TextBox={
  props:["modelValue"],emits:["update:modelValue"],
  render() { return h("button",{id:"textBox",onClick:()=>this.$emit("update:modelValue",42)},
    [typeof this.modelValue,this.modelValue].join("|")) }
}
export const Toggle={
  props:["modelValue","visible"],emits:["update:modelValue","update:visible"],
  render() {
    return h("button",{id:"toggle",onClick:()=>{
      this.$emit("update:modelValue",this.modelValue ? 0 : "false")
      this.$emit("update:visible",!this.visible)
    }},[typeof this.modelValue,this.modelValue,this.visible].join("|"))
  }
}
export function upper(text){return text.toUpperCase()}
export const Defaults={
  props:{
    id:String, variant:{default:"ghost"}, enabled:{default:true}, amount:{default:8},
    text:{default:"default"}, modelValue:{default:"initial"}
  },
  emits:["update:modelValue"],
  render(){
    const raw=this.$.vnode.props ?? {}
    const supplied=Object.hasOwn(raw,"variant") ? String(raw.variant) : "absent"
    return h("button",{id:this.id,onClick:()=>this.$emit("update:modelValue",null)},
      [supplied,this.variant,this.enabled,this.amount,this.text,this.modelValue].map(String).join("|"))
  }
}
export const Choice={
  props:["options","multiple","modelValue"],emits:["update:modelValue"],
  render(){
    const item=this.options[0]
    return h("button",{class:"choice",onClick:()=>{
      this.$emit("update:modelValue",this.multiple?[item.value]:item.value)
    }},item.label)
  }
}
export const Grid={
  props:["data","rowKey"],emits:["select"],
  data(){return {reverse:false,filter:"",active:this.data[0]}},
  computed:{size(){return this.data.length}},
  methods:{first(){return this.data[0]}},
  render(){
    if(this.$slots.default) throw Error("Named cell created an empty default slot")
    const key=this.rowKey
    const rows=this.data.filter(r=>String(r[key]).includes(this.filter))
      .sort((a,b)=>String(a[key]).localeCompare(String(b[key])))
    if (this.reverse) rows.reverse()
    return h("section",[
      h("button",{class:"sort",onClick:()=>this.reverse=!this.reverse},"Sort"),
      h("input",{class:"filter",onInput:e=>this.filter=e.target.value}),
      ...rows.map((row,index)=>h("button",{class:"row",key:row[key],onClick:()=>this.$emit("select",row)},
        this.$slots.cell({row,index,value:row[key]})))
    ])
  }
}
export default Action
