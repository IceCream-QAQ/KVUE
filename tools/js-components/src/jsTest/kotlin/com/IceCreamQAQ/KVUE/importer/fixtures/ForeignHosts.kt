package com.IceCreamQAQ.KVUE.importer.fixtures

import com.IceCreamQAQ.KVUE.importer.fixtures.foreign.ForeignCommonJs
import com.IceCreamQAQ.KVUE.importer.fixtures.foreign.ForeignCounter
import com.IceCreamQAQ.KVUE.importer.fixtures.foreign.ForeignDefault
import com.IceCreamQAQ.KVUE.importer.fixtures.foreign.ForeignFunctional
import com.IceCreamQAQ.KVUE.importer.fixtures.foreign.ForeignOptions
import com.IceCreamQAQ.KVUE.importer.fixtures.elementplus.ElButton
import com.IceCreamQAQ.KVUE.importer.fixtures.elementplus.ElInput
import com.IceCreamQAQ.KVUE.importer.fixtures.elementplus.ElInputVue
import com.IceCreamQAQ.KVUE.importer.fixtures.elementplus.ElInputInstance
import com.IceCreamQAQ.KVUE.importer.fixtures.elementplus.ElTable
import com.IceCreamQAQ.KVUE.importer.fixtures.elementplus.ElTableColumn
import com.IceCreamQAQ.KVUE.`fun`.jso
import com.IceCreamQAQ.KVUE.importer.fixtures.foreign.ForeignCounterVue
import com.IceCreamQAQ.KVUE.importer.fixtures.foreign.ForeignCounterInstance
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceCounterVue
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceCounterInstance
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceArrayVue
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceArrayInstance
import com.IceCreamQAQ.KVUE.ComponentRef
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceArray
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceCommonJs
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceCounter
import com.IceCreamQAQ.KVUE.importer.fixtures.source.SourceFunctional
import com.IceCreamQAQ.KVUE.Component
import com.IceCreamQAQ.KVUE.annotation.VueComponent
import com.IceCreamQAQ.KVUE.provided
import com.IceCreamQAQ.KVUE.vdom.RenderFun
import com.IceCreamQAQ.KVUE.kvui.button
import com.IceCreamQAQ.KVUE.kvui.div
import com.IceCreamQAQ.KVUE.kvui.text
import com.IceCreamQAQ.KVUE.vdom.knode.style

internal object ImportedRefProbe {
    lateinit var input: ComponentRef<ElInputInstance>
    lateinit var foreign: ComponentRef<ForeignCounterInstance>
    lateinit var source: ComponentRef<SourceCounterInstance>
    lateinit var options: ComponentRef<SourceArrayInstance>
    val events = mutableListOf<String>()
}

@VueComponent
internal class ForeignHost : Component() {
    private val child = ForeignCounterVue.ref().also { ImportedRefProbe.foreign = it }
    private var label by ref("left")
    private var eventLog by ref("")
    private var modelValue by ref(0.0)
    private var bulkLog by ref("")
    private var accepted by ref(0.0)

    override val body = RenderFun {
        ForeignCounter(
            label = label,
            start = 2.0,
            note = provided(null),
            contentProp = "a prop named content",
            format = { values -> "format:${values.size}:${values[1]}" },
            onChange = { value, source -> eventLog = "$source:${value.toInt()}" },
            onUpdateModelValue = { modelValue = it },
            onBulk = { values -> bulkLog = "${values.size}:${values[1]}:${values[2]}" },
            key = "left",
        ) {
            slots.header { div { text("named slot") }.property("data-foreign-header", "") }
            slots.item {
                val value: String = row.name
                val position = this.index.toInt()
                val message = "$value:$position:$selected:$dataId:$slotPropsProp:" + format("ok")
                div { text(message) }.property("data-foreign-row", position)
            }
            div { text("default slot") }.property("data-foreign-slot", "")
        }
            .ref(child).onChange { value, _ -> ImportedRefProbe.events += "changed:$value" }
        ForeignCounter(label = "right", key = "right")
        ForeignFunctional(label = "functional")
        ForeignDefault()
        ForeignCommonJs()
        ForeignOptions(label = "options", onAccepted = { accepted = it })
        button(onClick = { label = "renamed" }) { text("rename") }.property("data-action", "rename")
        div { text(eventLog) }.property("data-foreign-event", "")
        div { text(modelValue.toInt().toString()) }.property("data-foreign-model", "")
        div { text(bulkLog) }.property("data-foreign-bulk", "")
        div { text(accepted.toInt().toString()) }.property("data-foreign-accepted", "")
    }
}

@VueComponent
internal class ElementPlusHost : Component() {
    private val input = ElInputVue.ref().also { ImportedRefProbe.input = it }
    private var text by ref("seed")
    private var clicks by ref(0)
    private var disabled by ref(false)

    override val body = RenderFun {
        ElButton(type = "primary", disabled = disabled) {
            div { text("Element Plus button") }
        }.style { this["marginRight"] = "8px" }.onClick { clicks++ }
        ElInput(vModel = text, placeholder = "Type here").ref(input)
            .onUpdateModelValue { ImportedRefProbe.events += "model:$text" }
        ElTable(data = arrayOf<Any>(jso("name" to text))) {
            ElTableColumn(label = "Name") {
                slots.default {
                    val label = row.name as String
                    val position = this.index.toInt()
                    div { text("$position:$label") }.property("data-table-cell", "")
                }
            }
        }
        button(onClick = { disabled = true }) { text("disable") }.property("data-action", "disable")
        div { text(text) }.property("data-el-value", "")
        div { text(clicks.toString()) }.property("data-el-count", "")
    }
}

@VueComponent
internal class SourceHost : Component() {
    private val child = SourceCounterVue.ref().also { ImportedRefProbe.source = it }
    private val array = SourceArrayVue.ref().also { ImportedRefProbe.options = it }
    private var label by ref("source")
    private var changed by ref("")
    private var selected by ref("")
    private var model by ref("")
    private var accepted by ref(0.0)

    override val body = RenderFun {
        SourceCounter(
            title = label,
            note = provided(null),
            onChanged = { value, title -> changed = "$title:${value.toInt()}" },
            onUpdateModelValue = { values -> model = "${values.size}:${values[1]}" },
        ).ref(child)
        SourceArray(caption = provided("array caption"), onSelected = { values -> selected = "${values[0]}:${values[1]}" }).ref(array)
        SourceCommonJs(onAccepted = { accepted = it })
        SourceFunctional(label = "JSDoc functional")
        button(onClick = { label = "renamed source" }) { text("rename source") }.property("data-action", "rename-source")
        div { text(changed) }.property("data-source-changed", "")
        div { text(selected) }.property("data-source-selected", "")
        div { text(model) }.property("data-source-model", "")
        div { text(accepted.toInt().toString()) }.property("data-source-accepted", "")
    }
}
