@file:OptIn(kotlin.js.ExperimentalJsExport::class)

package com.IceCreamQAQ.KVUE.diagnostics

// Keep the JavaScript boundary small. Only literal data crosses it, never preview
// objects, functions or Kotlin compiler types. Unknown type relations stay null.
private fun strings(values: Array<String>?): List<String> = values?.toList().orEmpty()

private fun exportIssue(issue: KvueDiagnostic): dynamic {
    val result = js("({})")
    result.code = issue.code
    result.message = issue.message
    result.anchor = issue.anchor
    result.severity = issue.severity.name
    return result
}

@JsExport
fun diagnoseKvueCall(supplied: Array<String>, required: Array<String>, arguments: Array<dynamic>): Array<dynamic> {
    val args = arguments.map { arg ->
        val b = arg.binding
        val binding = if (b == null) null else BindingFacts(
            prop = b.prop, event = b.event, variadic = b.variadic == true, nativeDom = b.nativeDom == true,
            reference = b.reference == true, variable = b.variable, isVal = b.isVal,
            setterVisible = b.setterVisible, acceptsEvent = b.acceptsEvent, acceptsNullableAny = b.acceptsNullableAny,
            hasProp = b.hasProp, hasEventValue = b.hasEventValue, booleanTarget = b.booleanTarget == true,
        )
        val values = arg.values.unsafeCast<Array<dynamic>>().map { value ->
            DomainValue(value.type, value.constant, value.type != null)
        }
        CallArgument(arg.anchor, arg.name, strings(arg.domain), values, binding)
    }
    return CallDiagnostics.call(supplied.toSet(), required.toList(), args).map(::exportIssue).toTypedArray()
}

@JsExport
fun diagnoseKvueProp(name: String, required: Boolean, isVal: Boolean, delegated: Boolean,
                     propertyCall: Boolean, arguments: Int): dynamic {
    val declaration = ComponentDiagnostics(null, emptyList()).property(name, prop = true, emit = false,
        expose = false, visibility = "PUBLIC", setter = null, receiver = false, isVal = isVal,
        delegated = delegated, variadic = false, listener = false, nullable = false, callback = null)
    val issue = declaration ?: CallDiagnostics.prop(name, required,
        if (propertyCall) "com.IceCreamQAQ.KVUE.Component.property" else null, arguments,
        if (propertyCall) arguments else null)
    return issue?.let(::exportIssue)
}

@JsExport
fun diagnoseKvueSlot(direct: Boolean, capturesLocal: Boolean): dynamic =
    CallDiagnostics.slot(ownerIsSlot = false, enclosingResolved = true, parameterType = CallDiagnostics.CONTENT,
        resultType = null, directStatement = direct, capturesLocal = capturesLocal)?.let(::exportIssue)
