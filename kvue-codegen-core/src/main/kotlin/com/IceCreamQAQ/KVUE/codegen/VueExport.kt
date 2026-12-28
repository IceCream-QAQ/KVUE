package com.IceCreamQAQ.KVUE.codegen

import com.squareup.kotlinpoet.*
import java.util.Base64

// Use the component schema after Kotlin/KSP resolution. The editor invokes
// this same renderer with the model constructed from unsaved declarations.
internal fun ComponentModel.vuePublicType(): String {
    fun key(value: String) = buildString {
        append('"')
        for (c in value) when {
            c=='"' || c=='\\' -> append('\\').append(c)
            c.code < 32 -> append("\\u").append(c.code.toString(16).padStart(4,'0'))
            else -> append(c)
        }
        append('"')
    }
    val variables = typeParameters.map { it.name }.toSet()
    fun ts(type: TypeName): String {
        if (type.isNullable) return "(" + ts(type.copy(nullable=false)) + ") | null"
        return when (type) {
            is TypeVariableName -> type.name.takeIf { it in variables } ?: "unknown"
            is ParameterizedTypeName -> when (type.rawType.canonicalName) {
                "kotlin.Array" -> "ReadonlyArray<" + ts(type.typeArguments.single()) + ">"
                "kotlin.js.Promise" -> "Promise<" + ts(type.typeArguments.single()) + ">"
                else -> {
                    val args = type.typeArguments
                    if (args.isNotEmpty() && type.rawType.canonicalName == "kotlin.Function" + (args.size - 1)) {
                        args.dropLast(1).mapIndexed { i,t -> "p$i: " + ts(t) }
                            .joinToString(", ", "(", ") => ") + ts(args.last())
                    } else "unknown"
                }
            }
            is LambdaTypeName -> type.parameters.mapIndexed { i,p -> "p$i: " + ts(p.type) }
                .joinToString(", ", "(", ") => ") + ts(type.returnType)
            STRING -> "string"
            BOOLEAN -> "boolean"
            BYTE, SHORT, INT, FLOAT, DOUBLE, NUMBER -> "number"
            UNIT -> "void"
            NOTHING -> "never"
            ANY -> "{}"
            else -> "unknown"
        }
    }
    fun fields(items: List<String>) = items.joinToString("; ", "{ ", " }")
    fun args(types: List<TypeName>) = types.mapIndexed { i,t -> "p$i: " + ts(t) }.joinToString(", ")
    val parameters = typeParameters.map { p ->
        val bounds = p.bounds.map(::ts).filterNot { it=="unknown" || it=="({}) | null" }
        if (bounds.isEmpty()) p.name else p.name + " extends " + bounds.joinToString(" & ")
    }.let { if (it.isEmpty()) "" else it.joinToString(", ", "<", ">") }
    val inputs = props.map {
        val type = if (it.domain.isEmpty()) ts(it.type) else it.domain.joinToString(" | ", transform=::key)
        "readonly " + key(it.wireName) + (if (it.required) ": " else "?: ") + type
    } + events.map { key(it.listenerName) + "?: (" + args(it.arguments) + ") => void" }
    val propsType = "import(\"vue\").VNodeProps & import(\"vue\").AllowedComponentProps & " + fields(inputs)
    val slots = fields((slotNames + scopedSlots.map { it.name }).distinct().map { name ->
        val schema = scopedSlots.find { it.name==name }
        val input = schema?.let { "scope: " + fields(it.properties.map { p -> "readonly " + key(p.wireName) + ": " + ts(p.type) }) }.orEmpty()
        key(name) + "?: (" + input + ") => unknown"
    })
    val instance = fields(methods.map { method ->
        val params = method.parameters.mapIndexed { i,p -> "p$i" + (if (p.optional) "?" else "") + ": " + ts(p.type) }
        key(method.wireName) + params.joinToString(", ", "(", "): ") + ts(method.returnType)
    } + exposedProperties.map { (if (it.mutable) "" else "readonly ") + key(it.wireName) + ": " + ts(it.type) })
    val emit = fields(events.map { event ->
        val rest = args(event.arguments).let { if (it.isEmpty()) "" else ", $it" }
        "(event: " + key(event.eventName) + rest + "): void"
    })
    return "$parameters(props: $propsType, ctx?: unknown, expose?: (instance: $instance) => void) => " +
        "import(\"vue\").VNode & { readonly __ctx?: { props: $propsType; slots: $slots; emit: $emit; " +
        "expose(instance: $instance): void; attrs: {} } }"
}

internal fun FileSpec.Builder.addVueExport(model: ComponentModel) {
    val name = model.exportName
    val factory = "__kvue_export_$name"
    val meta = listOf(name,model.className.simpleName,factory,model.vuePublicType()).joinToString("\t")
    // A single versioned record travels with the generated source. Consumers
    // do not parse Kotlin declarations or rely on compiler-mangled names.
    addFileComment("\nKVUE_EXPORT_V1·%L",Base64.getEncoder().encodeToString(meta.toByteArray()))
    addFunction(FunSpec.builder(factory)
        .addAnnotation(AnnotationSpec.builder(ClassName("kotlin","OptIn"))
            .addMember("%T::class",ClassName("kotlin.js","ExperimentalJsExport")).build())
        .addAnnotation(ClassName("kotlin.js","JsExport"))
        .returns(Dynamic)
        .addStatement("return %T.definition.vue",model.generatedName)
        .build())
}
