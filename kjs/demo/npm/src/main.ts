import {createApp,type Component} from "vue"
import {Action} from "sample-controls"
import {gridSummary,screen,original,unmounted,definition,hasButton} from "./Entry.kt"
if (original() !== Action || definition() !== Action) throw Error("Lost the original Vue component")
function mount() {
  const app=createApp(screen() as Component)
  app.mount("#app")
  return app
}
let app=mount()
Object.assign(window,{gridSummary,hasButton,remount(){app=mount()},dispose(){app.unmount();return unmounted()&&!hasButton()}})
