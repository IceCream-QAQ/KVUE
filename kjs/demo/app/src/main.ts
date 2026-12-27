import { createApp, watch, type Ref } from "vue"
import { matrix } from "./TableMatrix.kt"
import { fieldReferences, rawCount, readonlyFields, singleProperty } from "./NativeRows.kt"
import { bookshelf, reactiveProbe, recordProbe } from "./Entry.kt"

const pages: number = recordProbe().meta.pages
const count: Ref<number> = rawCount()
const selected: Ref<number> = singleProperty()
const title: Ref<string> = fieldReferences().title
const locked: Readonly<Ref<number>> = readonlyFields().pages
let seen = 0
const stop = watch(singleProperty(), value => { seen = value }, {immediate: true})
stop()
if (count.value !== 5 || selected.value !== 5 || title.value !== "A" || locked.value !== 5 || seen !== 5)
  throw Error("Broken Vue property reference contract")
if (pages !== 8 || reactiveProbe() !== 17) throw Error("Broken KVUE record/ref contract")
createApp(window.location.search === "?matrix" ? matrix() : bookshelf()).mount("#app")
