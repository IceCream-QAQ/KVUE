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
