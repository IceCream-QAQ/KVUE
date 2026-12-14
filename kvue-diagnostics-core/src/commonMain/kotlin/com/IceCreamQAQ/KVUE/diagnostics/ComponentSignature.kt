package com.IceCreamQAQ.KVUE.diagnostics

/** Names visible to the DSL. Type rendering and symbol ownership stay with the caller. */
data class ComponentSignature(
    val propNames: List<String>,
    val events: List<EventSignature>,
    val bindingNames: List<String>,
    val exposed: List<ExposedName>,
    val slotNames: List<String>,
    val hasInstance: Boolean,
) {
    fun bindingNameConflicts(): List<String> {
        val names = (propNames + events.map { it.parameterName } + listOf("key", "content")).toMutableSet()
        return bindingNames.filter { !names.add(it) }
    }

    fun exposedNameConflicts(): List<String> {
        val names = mutableSetOf("asDynamic", "rawInstance", "invokeExposed", "readExposed", "writeExposed", "equals", "hashCode", "toString")
        val wireNames = mutableSetOf<String>()
        return exposed.filter { !names.add(it.name) || !wireNames.add(it.wireName) }.map { it.name }
    }
}

data class EventSignature(val propertyName: String, val eventName: String, val parameterName: String)
data class ExposedName(val name: String, val wireName: String)
data class JsImportFacts(val module: String, val exportName: String)

fun validEventName(name: String): Boolean = name.split('-', ':').all { segment ->
    segment.isNotEmpty() && segment.all { it.isLetterOrDigit() || it == '_' }
}
