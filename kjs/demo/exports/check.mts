import {RowPickerComponent as Picker} from "./widgets.mjs"

const books = Picker({rows:[{title:"Ada"}], onSelected: book => book.title}, undefined, api => {
  api.first().title.toUpperCase()
  // @ts-expect-error private props are not exposed
  api.rows
  // @ts-expect-error different row type
  api.first().penName
})
const authors = Picker({rows:[{penName:"Ada"}], onSelected: author => author.penName})
type Row<T extends {__ctx?:unknown}> = NonNullable<T["__ctx"]>
type Item = Parameters<NonNullable<Row<typeof books>["slots"]["item"]>>[0]
declare const item:Item
item.choose()
item.index.toFixed()
item.row.title.toUpperCase()
// @ts-expect-error use the JS slot field name
item.select()
// @ts-expect-error incorrect callback arity
item.choose(1)
// @ts-expect-error independent generic invocation
const wrong:typeof authors=books
