import { createApp } from "vue"
import { bookshelf, reactiveProbe, recordProbe } from "./Entry.kt"

const pages: number = recordProbe().meta.pages
if (pages !== 8 || reactiveProbe() !== 17) throw Error("Broken KVUE record/ref contract")
createApp(bookshelf()).mount("#app")
