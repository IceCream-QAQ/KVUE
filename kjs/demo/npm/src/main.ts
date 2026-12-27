import {createApp,type Component} from "vue"
import {Action} from "sample-controls"
import {screen,original,unmounted} from "./Entry.kt"
if (original() !== Action) throw Error("Lost the original Vue component")
const app=createApp(screen() as Component)
app.mount("#app")
Object.assign(window,{dispose(){app.unmount();return unmounted()}})
