package com.IceCreamQAQ.KVUE.diagnostics

data class CallbackFacts(
    val suspend: Boolean, val reflect: Boolean, val receiver: Boolean, val returnsUnit: Boolean,
    val parameters: List<String?>, val concrete: Boolean = true,
)

/**
 * One validator per component. KSP validates before materializing KotlinPoet signatures,
 * while the IDE bridge replays the same checks on detached facts after its K2 read action.
 */
class ComponentDiagnostics(private val jsImport: JsImportFacts?, private val typeParameters: List<String>) {
    private val js get() = jsImport != null
    private val declaredSlots = mutableSetOf<Pair<Int, String>>()

    fun header(
        vue: Boolean, topLevel: Boolean, visibility: String, isInterface: Boolean, isClass: Boolean,
        isAbstract: Boolean, sealed: Boolean, bounded: Boolean, supertypes: List<String>, noArgConstructors: List<String>,
    ): List<KvueDiagnostic> = buildList {
        if (vue && js) add(KvueDiagnostic("COMPONENT_ANNOTATIONS", "Use either @VueComponent or @JsComponent."))
        if (!topLevel) add(KvueDiagnostic("COMPONENT_NESTING", "Components must be top-level."))
        if (!accessible(visibility)) add(KvueDiagnostic("COMPONENT_VISIBILITY", "Components must be public or internal."))
        if (jsImport != null) {
            if (!isInterface || jsImport.module.isBlank() || jsImport.exportName.isBlank())
                add(KvueDiagnostic("JS_IMPORT", "@JsComponent requires an interface and a non-empty import."))
            if (bounded) add(KvueDiagnostic("JS_TYPE_BOUNDS", "@JsComponent only supports unconstrained type parameters."))
        } else {
            if (typeParameters.isNotEmpty()) add(KvueDiagnostic("COMPONENT_GENERIC", "@VueComponent requires a non-generic class."))
            if (!isClass || isAbstract || sealed) add(KvueDiagnostic("COMPONENT_CLASS", "@VueComponent requires a concrete class."))
            if ("com.IceCreamQAQ.KVUE.Component" !in supertypes)
                add(KvueDiagnostic("COMPONENT_BASE", "@VueComponent must extend com.IceCreamQAQ.KVUE.Component."))
            if (noArgConstructors.none(::accessible))
                add(KvueDiagnostic("COMPONENT_CONSTRUCTOR", "Component constructor must be callable without arguments."))
        }
    }

    fun collisions(component: String, occupied: Collection<String>, renderGroupExtension: Boolean): List<KvueDiagnostic> = buildList {
        for (name in generatedNames(component)) {
            if (name in occupied) add(KvueDiagnostic("GENERATED_CLASS", "Generated name '$name' is already declared."))
        }
        if (renderGroupExtension) add(KvueDiagnostic("GENERATED_FUNCTION", "A RenderGroup.${component.substringAfterLast('.')} extension is already declared."))
    }

    fun property(
        name: String, prop: Boolean, emit: Boolean, expose: Boolean, visibility: String, setter: String?,
        receiver: Boolean, isVal: Boolean, delegated: Boolean, variadic: Boolean, listener: Boolean,
        nullable: Boolean, callback: CallbackFacts?, resolved: Boolean = true,
    ): KvueDiagnostic? {
        val unitCallback = callback != null && !nullable && !callback.suspend && !callback.receiver && callback.returnsUnit
        return when {
            expose && (prop || emit) -> KvueDiagnostic("EXPOSE_ANNOTATIONS", "@Expose cannot be combined with @Prop or @Emit.")
            expose && (receiver || !accessible(visibility) || (!isVal && !accessible(setter))) ->
                KvueDiagnostic("EXPOSE_PROPERTY", "@Expose requires an accessible property and setter.")
            prop && emit -> KvueDiagnostic("PROP_EMIT", "A property cannot be both @Prop and @Emit.")
            !expose && (!isVal || (!js && !delegated)) -> KvueDiagnostic("PROP_DELEGATE", "Props and emits require delegated vals.")
            !resolved -> KvueDiagnostic("PROPERTY_TYPE", "Cannot resolve the type of '$name' in this component.")
            expose -> null
            variadic && (!js || callback?.parameters != ARRAY_ARGUMENT) ->
                KvueDiagnostic("CALLBACK_VARIADIC", "Variadic callbacks require a single array argument on @JsComponent.")
            listener && (!js || variadic || !unitCallback) ->
                KvueDiagnostic("LISTENER_SIGNATURE", "A JS listener prop must be a non-null function returning Unit.")
            emit && (!unitCallback || callback.reflect || !callback.concrete) ->
                KvueDiagnostic("EMIT_SIGNATURE", "@Emit requires a non-null function returning Unit without a receiver.")
            else -> null
        }
    }

    fun exposedMethod(
        name: String, visibility: String, generic: Boolean, receiver: Boolean, suspend: Boolean, vararg: Boolean,
        defaults: Boolean, variadic: Boolean, optional: Boolean, parameters: List<String?>, resolved: Boolean = true,
    ): KvueDiagnostic? = when {
        !accessible(visibility) || generic || receiver || suspend || vararg || defaults || (variadic && !js) ->
            KvueDiagnostic("EXPOSE_METHOD", "@Expose requires an accessible, non-generic, non-suspend method without receiver, varargs or default parameters. Use a dedicated wrapper method.")
        !resolved -> KvueDiagnostic("EXPOSE_TYPE", "Cannot resolve exposed method '$name'.")
        variadic && parameters != ARRAY_ARGUMENT ->
            KvueDiagnostic("EXPOSE_VARIADIC", "Variadic exposed JS methods must take one Array<Any?>.")
        optional && !js -> KvueDiagnostic("JS_OPTIONAL", "@JsOptional is only supported on imported JS schemas.")
        else -> null
    }

    fun slot(owner: Int, name: String, isInterface: Boolean, visibility: String, parameters: List<String>): KvueDiagnostic? = when {
        name.isBlank() || !declaredSlots.add(owner to name) ->
            KvueDiagnostic("SLOT_NAMES", "Slot names must be non-empty and unique within a component.")
        !isInterface || parameters != typeParameters || !accessible(visibility) ->
            KvueDiagnostic("SLOT_SCHEMA", "@Slot requires an accessible nested interface with the component's type parameters.")
        else -> null
    }

    fun slotField(isVal: Boolean, receiver: Boolean, visibility: String): KvueDiagnostic? =
        if (!isVal || receiver || !accessible(visibility))
            KvueDiagnostic("SLOT_FIELD", "Slot props must be accessible vals without a receiver.")
        else null

    fun slotFields(wireNames: List<String>): KvueDiagnostic? =
        if (wireNames.distinct().size != wireNames.size) KvueDiagnostic("SLOT_FIELD_NAMES", "Duplicate slot prop name.")
        else null

    /** The optional member key lets source adapters report at the original declaration. */
    fun model(model: ComponentSignature, report: (KvueDiagnostic, String?) -> Unit) {
        val parameters = mutableSetOf("key", "content")
        val events = mutableSetOf<String>()
        for (prop in model.propNames) {
            if (!parameters.add(prop)) report(KvueDiagnostic("DSL_PARAMETER",
                "DSL parameter '$prop' conflicts with another parameter or reserved name."), prop)
        }
        for (event in model.events) {
            if (!validEventName(event.eventName)) {
                report(KvueDiagnostic("EVENT_NAME", "Unsupported event name: ${event.eventName}"), event.propertyName)
                continue
            }
            if (!parameters.add(event.parameterName)) report(KvueDiagnostic("DSL_PARAMETER",
                "DSL parameter '${event.parameterName}' conflicts with a prop or another event."), event.propertyName)
            if (!events.add(event.eventName)) report(KvueDiagnostic("DUPLICATE_EVENT",
                "Event '${event.eventName}' is declared more than once."), event.propertyName)
        }
        if (model.slotNames.any(String::isBlank)) report(KvueDiagnostic("SLOT_NAME", "Slot names cannot be empty."), null)
        model.bindingNameConflicts().forEach {
            report(KvueDiagnostic("BINDING_NAMES", "Binding parameter '$it' conflicts with an existing DSL parameter."), null)
        }
        model.exposedNameConflicts().forEach {
            report(KvueDiagnostic("EXPOSE_NAMES", "Exposed member '$it' conflicts with another member or a reserved instance API."), it)
        }
        if (!model.hasInstance && model.exposed.isNotEmpty())
            report(KvueDiagnostic("FUNCTIONAL_EXPOSE", "Functional components have no public component instance."), null)
    }

    private fun accessible(visibility: String?) = visibility == "PUBLIC" || visibility == "INTERNAL"

    companion object {
        fun generatedNames(component: String): List<String> = listOf("Vue", "Node", "Instance").map {
            component + it
        }

        const val RENDER_GROUP = "com.IceCreamQAQ.KVUE.vdom.RenderGroup"
        private val ARRAY_ARGUMENT = listOf("kotlin.Array")
    }
}
