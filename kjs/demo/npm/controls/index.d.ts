import type {VNode} from "vue"
type WireProps = {
  content?: string, contentProp?: number, slotDefault?: string, "on-click"?: number,
  key?: string, ref?: string
}
type Wire<P> = new () => {
  $props: P & WireProps
  $emit: (event: "click", value: string) => void
  $slots: { default?(): VNode[] }
}
// A constrained callable may coexist with a concrete Vue constructor.
// Its internal expose signature must not replace the selected instance.
export declare const CamelFirst: Wire<{ariaLabel: string, "aria-label": number}> &
  (<T extends readonly unknown[]>(props: {data:T}) => VNode & {
    __ctx?: {props:{data:T},emit:{},slots:{},expose(instance:{internal():T}):void}
  })
export declare const DashFirst: Wire<{"aria-label": string, ariaLabel: number}>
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
type TextValue = string | number
export declare const TextBox: new () => {
  $props: {modelValue: TextValue, "onUpdate:modelValue"?: (value: TextValue) => void}
  $slots: {}
  $emit: (event: "update:modelValue", value: TextValue) => void
}
export declare const Toggle: new () => {
  $props: {
    modelValue: boolean | string | number
    "onUpdate:modelValue"?: (value: boolean | string | number) => void
    visible: boolean
    "onUpdate:visible"?: (value: boolean) => void
  }
  $slots: {}
  $emit: (event: "update:visible", value: boolean) => void
}
export declare function upper(text: string): string
export declare const Defaults: new () => {
  $props: {
    id: string
    variant?: "outline" | "ghost" | null
    enabled?: boolean
    amount?: number
    text?: string
    modelValue?: string | null
    "onUpdate:modelValue"?: (value: string | null) => void
  }
  $slots: {}
  $emit: (event: "update:modelValue", value: string | null) => void
}

type GridProps<R> = {
  data: readonly R[]
  rowKey: keyof R & string
  onSelect?: (row: R) => void
}
type ChoiceProps<V, Multi extends boolean> = {
  options: readonly {value: V, label: string}[]
  multiple: Multi
  modelValue: Multi extends true ? V[] : V
  "onUpdate:modelValue"?: (value: Multi extends true ? V[] : V) => void
}
export declare const Choice: <V, Multi extends boolean>(props: ChoiceProps<V, Multi>) => VNode & {
  __ctx?: { props: ChoiceProps<V, Multi>, emit: {}, slots: {} }
}
export declare const Grid: <R>(props: GridProps<R>) => VNode & {
  __ctx?: {
    props: GridProps<R>
    emit: (event: "select", row: R) => void
    expose(instance: {first(): R, readonly size: number, active: R}): void
    slots: { cell(scope: { row: R, index: number, value: unknown }): unknown }
  }
}
export default Action
