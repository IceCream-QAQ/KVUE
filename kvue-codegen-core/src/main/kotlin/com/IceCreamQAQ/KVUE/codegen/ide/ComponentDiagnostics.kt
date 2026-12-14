package com.IceCreamQAQ.KVUE.codegen.ide

import com.IceCreamQAQ.KVUE.codegen.ComponentModel
import com.IceCreamQAQ.KVUE.diagnostics.CallbackFacts
import com.IceCreamQAQ.KVUE.diagnostics.ComponentDiagnostics
import com.IceCreamQAQ.KVUE.diagnostics.KvueDiagnostic

/** Source facts not represented in the generated API model. No PSI or compiler handles. */
class ComponentFacts(
    vue: Boolean, topLevel: Boolean, visibility: String, isInterface: Boolean, isAbstract: Boolean, sealed: Boolean,
    bounded: Boolean, supertypes: List<String>, noArgConstructors: List<String>, isClass: Boolean = !isInterface,
) {
    private val declaration = linkedMapOf("vue" to vue, "topLevel" to topLevel, "visibility" to visibility,
        "interface" to isInterface, "class" to isClass, "abstract" to isAbstract, "sealed" to sealed, "bounded" to bounded,
        "supertypes" to ArrayList(supertypes), "noArgConstructors" to ArrayList(noArgConstructors))
    private val properties = arrayListOf<DiagnosticData>()
    private val methods = arrayListOf<DiagnosticData>()
    private val slots = arrayListOf<DiagnosticData>()
    private val fields = arrayListOf<DiagnosticData>()

    fun property(name: String, prop: Boolean, emit: Boolean, expose: Boolean, visibility: String,
                 setter: String?, receiver: Boolean, isVal: Boolean, delegated: Boolean, variadic: Boolean,
                 listener: Boolean, nullable: Boolean, function: Boolean, suspend: Boolean, reflect: Boolean,
                 functionReceiver: Boolean, returnsUnit: Boolean, parameters: List<String?>) {
        properties += linkedMapOf("name" to name, "prop" to prop, "emit" to emit, "expose" to expose,
            "visibility" to visibility, "setter" to setter, "receiver" to receiver, "val" to isVal,
            "delegated" to delegated, "variadic" to variadic, "listener" to listener, "nullable" to nullable,
            "function" to function, "suspend" to suspend, "reflect" to reflect, "functionReceiver" to functionReceiver,
            "returnsUnit" to returnsUnit, "parameters" to ArrayList(parameters))
    }

    fun exposedMethod(visibility: String, generic: Boolean, receiver: Boolean, suspend: Boolean,
                      vararg: Boolean, defaults: Boolean, parameters: List<String?>) {
        methods += linkedMapOf("visibility" to visibility, "generic" to generic, "receiver" to receiver,
            "suspend" to suspend, "vararg" to vararg, "defaults" to defaults, "parameters" to ArrayList(parameters))
    }

    fun slot(owner: Int, name: String, isInterface: Boolean, visibility: String, parameters: List<String>) {
        slots += linkedMapOf("owner" to owner, "name" to name, "interface" to isInterface,
            "visibility" to visibility, "parameters" to ArrayList(parameters))
    }

    fun slotField(isVal: Boolean, receiver: Boolean, visibility: String) {
        fields += linkedMapOf("val" to isVal, "receiver" to receiver, "visibility" to visibility)
    }

    fun request(model: ComponentModel, occupied: Collection<String> = emptyList(), renderGroupExtension: Boolean = false): DiagnosticData = linkedMapOf(
        "occupied" to ArrayList(occupied), "renderGroupExtension" to renderGroupExtension,
        "kind" to "component", "model" to IdeCodegenBridge.request(model), "declaration" to declaration,
        "properties" to properties, "methods" to methods, "slots" to slots, "fields" to fields,
    )
}

/** Decode the stable JDK-only request. KSP passes the same facts to ComponentDiagnostics directly. */
@Suppress("UNCHECKED_CAST")
internal fun componentDiagnostics(request: DiagnosticData): List<KvueDiagnostic> = buildList {
    val model = IdeCodegenBridge.decodeModel(request.getValue("model") as DiagnosticData)
    val rules = ComponentDiagnostics(model.jsImport?.diagnosticFacts(), model.typeParameters.map { it.name })
    val declaration = request.getValue("declaration") as DiagnosticData
    with(declaration) {
        addAll(rules.header(flag("vue"), flag("topLevel"), text("visibility"), flag("interface"),
            get("class") as? Boolean ?: !flag("interface"), flag("abstract"), flag("sealed"),
            flag("bounded"), strings("supertypes"), strings("noArgConstructors")))
    }
    if (isNotEmpty()) return@buildList
    addAll(rules.collisions(model.className.canonicalName, (request["occupied"] as? List<String>).orEmpty(),
        request["renderGroupExtension"] == true))
    for (property in request.parts("properties")) with(property) {
        val callback = if (flag("function")) CallbackFacts(flag("suspend"), flag("reflect"), flag("functionReceiver"),
            flag("returnsUnit"), get("parameters") as List<String?>) else null
        rules.property(text("name"), flag("prop"), flag("emit"), flag("expose"), text("visibility"),
            get("setter") as String?, flag("receiver"), flag("val"), flag("delegated"), flag("variadic"),
            flag("listener"), flag("nullable"), callback)?.let(::add)
    }
    for ((index, method) in request.parts("methods").withIndex()) with(method) {
        val exposed = model.methods[index]
        rules.exposedMethod(exposed.name, text("visibility"), flag("generic"), flag("receiver"), flag("suspend"),
            flag("vararg"), flag("defaults"), exposed.variadic, exposed.parameters.any { it.optional },
            get("parameters") as List<String?>)?.let(::add)
    }
    for (slot in request.parts("slots")) with(slot) {
        rules.slot(get("owner") as Int, text("name"), flag("interface"), text("visibility"), strings("parameters"))?.let(::add)
    }
    for (field in request.parts("fields")) with(field) {
        rules.slotField(flag("val"), flag("receiver"), text("visibility"))?.let(::add)
    }
    for (slot in model.scopedSlots) rules.slotFields(slot.properties.map { it.wireName })?.let(::add)
    rules.model(model.diagnosticSignature()) { issue, _ -> add(issue) }
}
