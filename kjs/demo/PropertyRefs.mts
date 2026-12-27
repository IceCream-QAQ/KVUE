// Copied next to the generated declarations after the production build.
import { fieldReferences, rawCount, readonlyFields, singleProperty } from "./current/kotlin_shelf/dual/NativeRows.export.mjs"
import { watch, type Ref } from "vue"

const raw: Ref<number> = rawCount()
const single: Ref<number> = singleProperty()
const named: Ref<string> = fieldReferences().title
const locked: Readonly<Ref<number>> = readonlyFields().pages
watch(singleProperty(), value => {
  const ok: number = value
  // @ts-expect-error an inferred number cannot be assigned to a string
  const wrong: string = value
})
// @ts-expect-error the original object holds a reference
const rawNumber: number = rawCount()
// @ts-expect-error the reference is not nested
singleProperty().value.value
// @ts-expect-error field payloads are independent
fieldReferences().pages.value = "five"
// @ts-expect-error the readonly adapter disallows writes to a payload
readonlyFields().pages.value = 6
// @ts-expect-error the readonly adapter also disallows replacing the reference
readonlyFields().pages = locked
