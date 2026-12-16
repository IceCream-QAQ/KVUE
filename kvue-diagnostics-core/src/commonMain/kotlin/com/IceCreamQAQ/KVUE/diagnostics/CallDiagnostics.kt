package com.IceCreamQAQ.KVUE.diagnostics

/** No compiler objects or KotlinPoet. IR and K2 keep the actual source anchors locally. */
enum class DiagnosticSeverity { ERROR, WARNING, INFO }

data class KvueDiagnostic(
    val code: String,
    val message: String,
    val anchor: Int = 0,
    val severity: DiagnosticSeverity = DiagnosticSeverity.ERROR,
) {
    val rendered: String get() = "KVUE: $message"
}

/** A resolved type parameter can lack a class name. Only defer checks for genuinely unknown types. */
data class DomainValue(val type: String?, val constant: String? = null, val resolved: Boolean = type != null)

data class BindingFacts(
    val prop: String, val event: String, val variadic: Boolean, val nativeDom: Boolean,
    val reference: Boolean, val variable: String?, val isVal: Boolean?, val setterVisible: Boolean?,
    val acceptsEvent: Boolean?, val acceptsNullableAny: Boolean?,
    // Older adapters cannot distinguish a missing callback from an incomplete expression.
    val hasProp: Boolean? = null, val hasEventValue: Boolean? = null,
    val booleanTarget: Boolean = false,
) {
    // vModel and bindModelValue share a prop. Named bindings keep their declared event types.
    val booleanModel: Boolean get() = booleanTarget && prop == "modelValue"
}

data class CallArgument(
    val anchor: Int, val name: String, val domain: List<String>, val values: List<DomainValue>,
    val binding: BindingFacts?,
)

object CallDiagnostics {
    const val BIND = "com.IceCreamQAQ.KVUE.annotation.VBind"
    const val DOMAIN = "com.IceCreamQAQ.KVUE.annotation.JsDomain"
    const val REQUIRED = "com.IceCreamQAQ.KVUE.annotation.RequiredBindingProp"
    const val PROVIDED = "com.IceCreamQAQ.KVUE.provided"
    const val SLOT = "com.IceCreamQAQ.KVUE.annotation.SlotDeclaration"
    const val PROP = "com.IceCreamQAQ.KVUE.annotation.Prop"
    const val CONTENT = "com.IceCreamQAQ.KVUE.vdom.ComponentContent"

    fun prop(name: String, required: Boolean, delegate: String?, arguments: Int, parameters: Int?): KvueDiagnostic? {
        if (required || delegate != "com.IceCreamQAQ.KVUE.Component.property" || arguments != 0 || parameters != 0) return null
        return KvueDiagnostic("OPTIONAL_PROP_DEFAULT",
            "Optional prop '$name' has no default value. Use property(default), or mark it @Prop(required = true).")
    }

    fun slot(ownerIsSlot: Boolean, enclosingResolved: Boolean?, parameterType: String?, resultType: String?,
             directStatement: Boolean, capturesLocal: Boolean): KvueDiagnostic? = when {
        ownerIsSlot || enclosingResolved == false -> null
        !directStatement || (parameterType != CONTENT && resultType != CONTENT) ->
            KvueDiagnostic("SLOT_PLACEMENT",
                "Declare slots directly in the component content block. Use the returned node for conditional registration.")
        capturesLocal -> KvueDiagnostic("SLOT_CAPTURE",
            "A named slot cannot capture a declaration from implicit default content. Move shared declarations before the component call, or into the individual slot.")
        else -> null
    }

    private fun accepts(value: DomainValue, domain: List<String>): Boolean = when (value.type) {
        null -> !value.resolved
        "kotlin.Nothing", "com.IceCreamQAQ.KVUE.OptionalProp.Omitted" -> true
        "kotlin.String" -> "string" in domain || value.constant?.let { "=$it" in domain } == true
        "kotlin.Float", "kotlin.Double", "kotlin.Int", "kotlin.Byte", "kotlin.Short" -> "number" in domain
        "kotlin.Boolean" -> "boolean" in domain
        else -> false
    }

    fun call(supplied: Collection<String>, required: List<String>, arguments: List<CallArgument>): List<KvueDiagnostic> = buildList {
        val bindings = arguments.mapNotNull { argument -> argument.binding?.let { argument.anchor to it } }
        val counts = bindings.groupingBy { it.second.prop }.eachCount()
        for (argument in arguments) {
            val domain = argument.domain
            if (domain.isEmpty()) continue
            val rejected = argument.values.filterNot { accepts(it, domain) }
            if (rejected.isNotEmpty()) {
                val options = domain.joinToString { it.removePrefix("=") }
                val unproven = domain.any { it.startsWith('=') } &&
                    rejected.all { it.type == "kotlin.String" && it.constant == null }
                val detail = if (unproven) " Cannot verify this String statically." else ""
                add(KvueDiagnostic("JS_DOMAIN", "'${argument.name}' requires one of $options.$detail", argument.anchor))
            }
        }
        for (name in required) {
            if (name !in supplied && name !in counts) {
                add(KvueDiagnostic("REQUIRED_PROP", "Required prop '$name' needs a value or a binding."))
            }
        }
        for ((anchor, binding) in bindings) {
            val prop = binding.prop
            val event = binding.event
            val variable = binding.variable
            fun report(code: String, message: String) { add(KvueDiagnostic(code, message, anchor)) }
            if (binding.hasProp == false || binding.hasEventValue == false) {
                report("BINDING_SIGNATURE", "A binding needs a prop '$prop' and an update callback '$event' with a value parameter.")
                continue
            }
            if (counts.getValue(prop) > 1) report("BINDING_ALIAS", "Use only one binding alias for '$prop'.")
            if (prop in supplied || event in supplied) {
                report("BINDING_CONFLICT", "A binding cannot be combined with '$prop' or '$event'.")
            }
            val accepts = if (binding.variadic) binding.acceptsNullableAny else binding.acceptsEvent
            when {
                !binding.reference -> report("BINDING_TARGET", "A binding needs a writable variable or property.")
                variable == null -> continue // Leave unresolved references to Kotlin.
                binding.isVal == true -> report("BINDING_READ_ONLY", "'$variable' is read-only; a binding needs a setter.")
                binding.setterVisible == false -> report("BINDING_SETTER", "Setter for '$variable' is not accessible here.")
                !binding.nativeDom && !binding.booleanModel && accepts == false -> report("BINDING_EVENT",
                    "The update event value cannot be assigned to '$variable'. Pass '$prop' and handle '$event' explicitly.")
            }
        }
    }
}
