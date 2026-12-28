package com.IceCreamQAQ.KVUE.codegen

import com.IceCreamQAQ.KVUE.diagnostics.ComponentSignature
import com.IceCreamQAQ.KVUE.diagnostics.EventSignature
import com.IceCreamQAQ.KVUE.diagnostics.ExposedName
import com.IceCreamQAQ.KVUE.diagnostics.JsImportFacts
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy

/** Build and editor adapters own source handles; this model contains no compiler/IDE objects. */
data class ComponentModel(
    val className: ClassName,
    val props: List<PropModel>,
    val events: List<EventModel>,
    val jsImport: JsImportModel? = null,
    val visibility: KModifier = KModifier.PUBLIC,
    val methods: List<ExposedMethodModel> = emptyList(),
    val exposedProperties: List<ExposedPropertyModel> = emptyList(),
    val hasInstance: Boolean = true,
    val slotNames: List<String> = emptyList(),
    val scopedSlots: List<SlotModel> = emptyList(),
    val typeParameters: List<TypeVariableName> = emptyList(),
    val exportName: String = "",
) {
    fun applied(name: ClassName): TypeName = if (typeParameters.isEmpty()) name else name.parameterizedBy(typeParameters)
    val generatedName = ClassName(className.packageName, className.simpleName + "Vue")
    val nodeName = ClassName(className.packageName, className.simpleName + "Node")
    val instanceName = ClassName(className.packageName, className.simpleName + "Instance")
    val instanceParameters = if (jsImport == null || methods.isNotEmpty() || exposedProperties.isNotEmpty()) typeParameters else emptyList()
    val instanceType: TypeName = if (instanceParameters.isEmpty()) instanceName else applied(instanceName)
    val contentName = generatedName.nestedClass("Content")
    val slotsName = generatedName.nestedClass("Slots")
    val generatedClassNames get() = listOfNotNull(generatedName, nodeName, instanceName.takeIf { hasInstance })
    val slotMembers: Map<String, String> get() {
        val used = mutableSetOf<String>()
        return (slotNames + scopedSlots.map { it.name }).distinct().sorted().associateWith { wire ->
            val parts = wire.split(Regex("[^\\p{L}\\p{N}_]+")).filter(String::isNotEmpty)
            var name = parts.firstOrNull().orEmpty() + parts.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
            if (name.isEmpty() || name.all { it == '_' }) name = "slot"
            if (name.first().isDigit()) name = "slot" + name.replaceFirstChar(Char::uppercaseChar)
            while (!used.add(name)) name += "Slot"
            name
        }
    }
    // Keep scope classifiers in a separate namespace from Content and Slots.
    val slotScopesName = generatedName.nestedClass("SlotScopes")
    fun slotScopeName(wire: String) = slotScopesName.nestedClass(slotMembers.getValue(wire))
    val fileName = className.simpleName + "KVueGenerated"

    val bindings: List<BindingModel> get() = props.mapNotNull { prop ->
        val event = events.singleOrNull { it.eventName.startsWith("update:") &&
            it.parameterName == eventParameterName("update:${prop.wireName}") }
        if (event == null || event.arguments.isEmpty()) null
        else BindingModel(prop, event)
    }

    fun diagnosticSignature() = ComponentSignature(
        propNames = props.map { it.name },
        events = events.map { EventSignature(it.propertyName, it.eventName, it.parameterName) },
        bindingNames = bindings.flatMap { it.parameterNames },
        exposed = methods.map { ExposedName(it.name, it.wireName) } + exposedProperties.map { ExposedName(it.name, it.wireName) },
        slotNames = slotNames,
        hasInstance = hasInstance,
    )

    fun bindingNameConflicts(): List<String> = diagnosticSignature().bindingNameConflicts()
    fun exposedNameConflicts(): List<String> = diagnosticSignature().exposedNameConflicts()
}

data class SlotModel(val name: String, val properties: List<SlotPropertyModel>)
data class SlotPropertyModel(val name: String, val wireName: String, val type: TypeName)

/** Field names must not shadow the rendering receiver's own API. */
fun slotPropertyNames(properties: List<SlotPropertyModel>): Map<String, String> {
    val used = mutableSetOf("slotProps", "slotProp", "addElement", "addVNode", "result", "equals", "hashCode", "toString")
    return properties.sortedBy { it.name }.associate { property ->
        var name = property.name
        while (!used.add(name)) name += "Prop"
        property.name to name
    }
}

data class ExposedParameterModel(val name: String, val type: TypeName, val optional: Boolean = false)
data class ExposedMethodModel(
    val name: String, val wireName: String, val parameters: List<ExposedParameterModel>,
    val returnType: TypeName, val variadic: Boolean = false,
)
data class ExposedPropertyModel(val name: String, val wireName: String, val type: TypeName, val mutable: Boolean = false)

data class BindingModel(val prop: PropModel, val event: EventModel) {
    val parameterNames: List<String> get() = listOf("bind" + prop.name.replaceFirstChar(Char::uppercaseChar)) +
        if (prop.wireName in listOf("modelValue", "model-value")) listOf("vModel") else emptyList()
}

data class JsImportModel(val module: String, val exportName: String) {
    fun diagnosticFacts() = JsImportFacts(module, exportName)
}

data class PropModel(
    val name: String,
    val wireName: String,
    val type: TypeName,
    val nullable: Boolean,
    val required: Boolean,
    val variadic: Boolean = false,
    val listener: Boolean = false,
    val domain: List<String> = emptyList(),
)

data class EventModel(
    val propertyName: String,
    val eventName: String,
    val arguments: List<TypeName>,
    val variadic: Boolean = false,
) {
    val parameterName: String get() = eventParameterName(eventName)
    val listenerName: String get() = "on" + eventName.replaceFirstChar(Char::uppercaseChar)
}

fun eventParameterName(name: String): String =
    "on" + name.split('-', ':').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }

fun validEventName(name: String): Boolean = com.IceCreamQAQ.KVUE.diagnostics.validEventName(name)
