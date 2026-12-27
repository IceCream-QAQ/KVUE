import type {VNode} from "vue"
export declare const Action: new () => {
  $props: {label: string, disabled?: boolean}
  $emit: (event: "click", value: string) => void
  $slots: { default?(): VNode[] }
}
export declare const Field: new () => {
  $props: { modelValue: string, "onUpdate:modelValue"?: (...args: [text: string]) => void }
  $emit: (event: "update:modelValue", value: string) => void
  $slots: {}
  focus(): void
}
export declare function upper(text: string): string
