package com.IceCreamQAQ.KVUE.codegen.ide

import com.IceCreamQAQ.KVUE.diagnostics.*

/** Builders keep the wire format on the core side of the IDE adapter. */
object EditorFacts {
    const val BIND = CallDiagnostics.BIND
    const val DOMAIN = CallDiagnostics.DOMAIN
    const val REQUIRED = CallDiagnostics.REQUIRED
    const val PROVIDED = CallDiagnostics.PROVIDED
    const val SLOT = CallDiagnostics.SLOT
    const val PROP = CallDiagnostics.PROP

    fun call(supplied: List<String>, required: List<String>, arguments: List<DiagnosticData>): DiagnosticData =
        linkedMapOf("kind" to "binding", "supplied" to ArrayList(supplied), "required" to ArrayList(required),
            "arguments" to ArrayList(arguments))

    fun argument(anchor: Int, name: String, domain: List<String>, values: List<DiagnosticData>,
                 binding: DiagnosticData?): DiagnosticData =
        linkedMapOf("anchor" to anchor, "name" to name, "domain" to ArrayList(domain),
            "values" to ArrayList(values), "binding" to binding)

    fun value(type: String?, constant: String?, resolved: Boolean = type != null): DiagnosticData =
        linkedMapOf("type" to type, "constant" to constant, "resolved" to resolved)

    fun binding(prop: String, event: String, variadic: Boolean, nativeDom: Boolean, reference: Boolean,
                variable: String?, isVal: Boolean?, setterVisible: Boolean?,
                acceptsEvent: Boolean?, acceptsNullableAny: Boolean?,
                hasProp: Boolean? = null, hasEventValue: Boolean? = null, booleanTarget: Boolean = false): DiagnosticData =
        linkedMapOf("prop" to prop, "event" to event, "variadic" to variadic, "nativeDom" to nativeDom,
            "reference" to reference, "variable" to variable, "isVal" to isVal, "setterVisible" to setterVisible,
            "acceptsEvent" to acceptsEvent, "acceptsNullableAny" to acceptsNullableAny,
            "hasProp" to hasProp, "hasEventValue" to hasEventValue, "booleanTarget" to booleanTarget)

    fun slot(ownerIsSlot: Boolean, enclosingResolved: Boolean?, parameterType: String?, resultType: String?,
             directStatement: Boolean, capturesLocal: Boolean): DiagnosticData =
        linkedMapOf("kind" to "slot", "ownerIsSlot" to ownerIsSlot, "enclosingResolved" to enclosingResolved,
            "parameterType" to parameterType, "resultType" to resultType, "direct" to directStatement,
            "capturesLocal" to capturesLocal)

    fun prop(name: String, required: Boolean, delegate: String?, arguments: Int, parameters: Int?): DiagnosticData =
        linkedMapOf("kind" to "prop", "name" to name, "required" to required, "delegate" to delegate,
            "arguments" to arguments, "parameters" to parameters)
}

internal fun propDiagnostic(prop: DiagnosticData) = with(prop) {
    CallDiagnostics.prop(text("name"), flag("required"), get("delegate") as String?,
        get("arguments") as Int, get("parameters") as Int?)
}

internal fun slotDiagnostic(slot: DiagnosticData) = with(slot) {
    CallDiagnostics.slot(flag("ownerIsSlot"), get("enclosingResolved") as Boolean?, get("parameterType") as String?,
        get("resultType") as String?, flag("direct"), flag("capturesLocal"))
}

@Suppress("UNCHECKED_CAST")
internal fun bindingDiagnostics(call: DiagnosticData) = CallDiagnostics.call(
    call.strings("supplied").toSet(), call.strings("required"), call.parts("arguments").map { argument ->
        val binding = (argument["binding"] as DiagnosticData?)?.run {
            BindingFacts(text("prop"), text("event"), flag("variadic"), flag("nativeDom"), flag("reference"),
                get("variable") as String?, get("isVal") as Boolean?, get("setterVisible") as Boolean?,
                get("acceptsEvent") as Boolean?, get("acceptsNullableAny") as Boolean?,
                get("hasProp") as Boolean?, get("hasEventValue") as Boolean?, get("booleanTarget") == true)
        }
        CallArgument(argument["anchor"] as Int, argument.text("name"), argument.strings("domain"),
            argument.parts("values").map {
                val type = it["type"] as String?
                DomainValue(type, it["constant"] as String?, it["resolved"] as? Boolean ?: (type != null))
            }, binding)
    },
)
