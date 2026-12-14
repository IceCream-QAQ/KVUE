package sample.diagnostics

import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.*
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.vdom.RenderGroup

@VueComponent class Good : Component() {
    override val body = RenderFun {}
}

@VueComponent class NeedsArgument(val id: String) : Component() { // EXPECT Component constructor must be callable without arguments.
    override val body = RenderFun {}
}

@VueComponent class PlainProp : Component() {
    @Prop val title = "title" // EXPECT Props and emits require delegated vals.
    @Emit val clicked: String by event() // EXPECT @Emit requires a non-null function returning Unit without a receiver.
    override val body = RenderFun {}
}

@JsComponent("ui") interface BadMethod {
    @Expose suspend fun open() // EXPECT @Expose requires an accessible, non-generic, non-suspend method without receiver, varargs or default parameters. Use a dedicated wrapper method.
}

@JsComponent("ui") interface BadSlot {
    @Slot("row") interface Row {
        var label: String // EXPECT Slot props must be accessible vals without a receiver.
    }
}

@JsComponent("ui") interface Taken // EXPECT Generated name 'sample.diagnostics.TakenVue' is already declared.
class TakenVue

@JsComponent("ui") interface Conflict // EXPECT A RenderGroup.Conflict extension is already declared.
fun RenderGroup.Conflict() {}
