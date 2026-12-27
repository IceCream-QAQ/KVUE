package widgets

import com.IceCreamQAQ.KVUE.*
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.annotation.Prop
import com.IceCreamQAQ.KVUE.kvui.span
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import npm.`sample-controls`.Action as Button
import npm.`sample-controls`.Field
import npm.`sample-controls`.upper

private fun <T> keep(value: T) = value

@VueComponent
class Widgets : Component() {
    @Prop(required = true) private val form by property<FormState>()
    override val body = RenderFun {
        val action = keep(Button)
        action(label = upper(form.text), onClick = { form.count++; form.text = it },
            slotDefault = { RenderFun { span("Clicks: "); span(form.count.toString()) } })
        Field(modelValue = form.text, onUpdateModelValue = { form.text = it },
            onExpose = { if (it == null) released = true else { released = false; it.focus() } })
    }
}
