import type { ButtonHTMLAttributes, InputHTMLAttributes } from "vue"

type Widget<P, E = {}, S = {}> = new () => {
  $props: P
  $emit: E
  $slots: S
}
type ActionProps = { variant?: "solid" | "quiet" | null; busy?: boolean }
type Click = { onClick?: (e: MouseEvent) => void }
export declare const BareAction: Widget<ActionProps>
export declare const NativeAction: Widget<ActionProps & ButtonHTMLAttributes>
export declare const CallbackAction: Widget<ActionProps & Click>
export declare const EmitAction: Widget<ActionProps & Click, (e: "click", ev: MouseEvent) => void>
export declare const NativeEditor: Widget<InputHTMLAttributes>
export declare const PasswordEditor: Widget<{
  modelValue: string
  type?: "number" | "text" | "password" | (string & {})
  autocomplete?: "" | "off" | (string & {})
  reversed?: (string & {}) | "text" | "number"
  nullable?: "text" | (string & {}) | null
  pattern?: "none" | `field-${string}`
  mode?: "" | "compact" | "large"
}, (event: "update:modelValue", value: string) => void>
export declare const ScalarEditor: Widget<
  { modelValue?: string | number; width?: string | number },
  (event: "update:modelValue", value: string | number) => void
>

interface Entry<T> { label: string; value: T; disabled?: boolean }
interface Person { id: number; name: string }
type Group<T> = { entries: readonly Entry<T>[]; modelValue: T }
type Change<T> = (event: "update:modelValue", value: T) => void
type Slots<T> = { item?(props: { entry: Entry<T>; value: T }): unknown }
type Context<T> = { props: Group<T>; emit: Change<T>; slots: Slots<T> }
export declare const TextPicker: Widget<Group<string>, Change<string>, Slots<string>>
export declare const Picker: <T>(p: Group<T>) => { __ctx?: Context<T> }
export declare const LimitedPicker: <T extends string | number>(
  p: Group<T>
) => { __ctx?: Context<T> }
export declare const UntypedPicker: Widget<Group<any>, Change<any>, Slots<any>>

type Value<T> = { value: T; label: string }
type Row<T> = Value<T> & {
  disabled?: boolean
  'aria-label'?: string | null
  ariaLabel?: string
}
type Entries<T> = { entries: readonly Row<T>[] }
export declare const MergedPicker: <T>(p: Entries<T>) => {
  __ctx?: { props: Entries<T>; emit: {}; slots: { item?(scope: { entry: Row<T> }): unknown } }
}

type GridProps<R> = { rows: readonly R[]; rowKey: keyof R }
type RowSlots<R> = { cell?(props: { row: R; index: number; value: unknown }): unknown }
export declare const People: Widget<GridProps<Person>, {}, RowSlots<Person>>
export declare const Grid: <R>(p: GridProps<R>) => {
  __ctx?: { props: GridProps<R>; emit: {}; slots: RowSlots<R> }
}
