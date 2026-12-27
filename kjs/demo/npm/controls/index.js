import {h} from "vue"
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
export function upper(text){return text.toUpperCase()}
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
  data(){return {reverse:false,filter:""}},
  render(){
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
