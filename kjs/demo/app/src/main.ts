import { createApp } from "vue"
import { matrix } from "./TableMatrix.kt"
import { bookshelf, reactiveProbe, recordProbe } from "./Entry.kt"

const pages: number = recordProbe().meta.pages
if (pages !== 8 || reactiveProbe() !== 17) throw Error("Broken KVUE record/ref contract")
createApp(window.location.search === "?matrix" ? matrix() : bookshelf()).mount("#app")
