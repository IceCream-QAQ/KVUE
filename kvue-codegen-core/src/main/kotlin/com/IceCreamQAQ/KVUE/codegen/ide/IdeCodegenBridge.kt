package com.IceCreamQAQ.KVUE.codegen.ide

import com.IceCreamQAQ.KVUE.codegen.*
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy

private typealias Fields = Map<String, Any?>

/**
 * Version 1 of the IDE boundary. Keys are part of the protocol. Only JDK maps,
 * lists, strings and booleans cross the loader boundary, never a KotlinPoet
 * object, K2 symbol or PSI element. Both ends use their own copy of this code.
 */
object IdeCodegenBridge {
    @JvmStatic fun protocolVersion(): Int = 1

    fun request(model: ComponentModel): Fields = with(model) {
        linkedMapOf(
            "class" to encode(className), "visibility" to visibility.name,
            "module" to jsImport?.module, "export" to jsImport?.exportName,
            "instance" to hasInstance, "slots" to ArrayList(slotNames),
            "parameters" to typeParameters.map { it.name },
            "bounds" to typeParameters.map { p -> p.bounds.map(::encode) },
            "props" to props.map { p ->
                linkedMapOf("name" to p.name, "wire" to p.wireName, "type" to encode(p.type),
                    "nullable" to p.nullable, "required" to p.required, "variadic" to p.variadic,
                    "listener" to p.listener, "domain" to ArrayList(p.domain))
            },
            "events" to events.map { e ->
                linkedMapOf("name" to e.propertyName, "event" to e.eventName,
                    "arguments" to e.arguments.map(::encode), "variadic" to e.variadic)
            },
            "methods" to methods.map { m ->
                linkedMapOf("name" to m.name, "wire" to m.wireName, "returns" to encode(m.returnType),
                    "variadic" to m.variadic, "arguments" to m.parameters.map { p ->
                        linkedMapOf("name" to p.name, "type" to encode(p.type), "optional" to p.optional)
                    })
            },
            "properties" to exposedProperties.map { p ->
                linkedMapOf("name" to p.name, "wire" to p.wireName, "type" to encode(p.type), "mutable" to p.mutable)
            },
            "scoped" to scopedSlots.map { s ->
                linkedMapOf("name" to s.name, "fields" to s.properties.map { p ->
                    linkedMapOf("name" to p.name, "wire" to p.wireName, "type" to encode(p.type))
                })
            },
        )
    }

    @JvmStatic fun generateDeclarations(request: Fields): Fields {
        val model = decodeModel(request)
        val result = declarations(model)
        if (request["publicValue"] != true) return result
        return result + ("publicType" to model.vuePublicType())
    }

    fun declarations(model: ComponentModel): Fields = linkedMapOf(
        "source" to ComponentCodegen.generate(model, declarationsOnly = true).single().toString(),
        "file" to model.fileName + ".kt",
        "classifiers" to model.generatedClassNames.map { it.simpleName },
        "callables" to arrayListOf(model.className.simpleName),
        "bindings" to model.bindings.flatMap { b -> b.parameterNames.map { it to b.prop.name } }.toMap(LinkedHashMap()),
        "slots" to model.scopedSlots.associateTo(LinkedHashMap()) { slot ->
            model.slotScopeName(slot.name).simpleName to slotPropertyNames(slot.properties).entries.associateTo(LinkedHashMap()) {
                it.value to "slot:${slot.name}:${it.key}"
            }
        },
    )

    private fun encode(type: TypeName): Fields {
        require(type.annotations.isEmpty()) { "Unsupported annotated type: $type" }
        val result = linkedMapOf<String,Any?>("nullable" to type.isNullable)
        result["kind"] = when (type) {
            Dynamic -> "dynamic"
            STAR -> "star"
            is ClassName -> {
                result["package"] = type.packageName
                result["names"] = ArrayList(type.simpleNames)
                "class"
            }
            is ParameterizedTypeName -> {
                result["raw"] = encode(type.rawType)
                result["arguments"] = type.typeArguments.map(::encode)
                "generic"
            }
            is TypeVariableName -> {
                result["name"] = type.name
                "variable"
            }
            is LambdaTypeName -> {
                result["receiver"] = type.receiver?.let(::encode)
                result["arguments"] = type.parameters.map { encode(it.type) }
                result["returns"] = encode(type.returnType)
                result["suspend"] = type.isSuspending
                "lambda"
            }
            is WildcardTypeName -> {
                result["type"] = encode((type.inTypes.ifEmpty { type.outTypes }).single())
                if (type.inTypes.isEmpty()) "out" else "in"
            }
        }
        return result
    }

    private fun Fields.text(key: String) = getValue(key) as String
    private fun Fields.flag(key: String) = getValue(key) as Boolean
    private fun Fields.strings(key: String) = (getValue(key) as List<*>).map { it as String }
    @Suppress("UNCHECKED_CAST")
    private fun Fields.parts(key: String) = getValue(key) as List<Fields>
    @Suppress("UNCHECKED_CAST")
    private fun Fields.type(key: String) = decodeType(getValue(key) as Fields)
    private fun decodeType(f: Fields): TypeName = with(f) {
        val type = when (text("kind")) {
            "class" -> ClassName(text("package"), strings("names"))
            "generic" -> (type("raw") as ClassName).parameterizedBy(parts("arguments").map(::decodeType))
            "variable" -> TypeVariableName(text("name"))
            "dynamic" -> Dynamic
            "star" -> STAR
            "out" -> WildcardTypeName.producerOf(type("type"))
            "in" -> WildcardTypeName.consumerOf(type("type"))
            "lambda" -> LambdaTypeName.get(
                receiver = get("receiver")?.let { type("receiver") },
                parameters = parts("arguments").map { ParameterSpec.unnamed(decodeType(it)) },
                returnType = type("returns"),
            ).copy(suspending = flag("suspend"))
            else -> error("Unknown type: ${get("kind")}")
        }
        if (type.isNullable == flag("nullable")) type else type.copy(nullable = flag("nullable"))
    }

    internal fun decodeModel(data: Fields): ComponentModel = with(data) {
        ComponentModel(
            type("class") as ClassName,
            parts("props").map { p ->
                PropModel(p.text("name"), p.text("wire"), p.type("type"), p.flag("nullable"), p.flag("required"),
                    p.flag("variadic"), p.flag("listener"), p.strings("domain"))
            },
            parts("events").map { e ->
                EventModel(e.text("name"), e.text("event"), e.parts("arguments").map(::decodeType), e.flag("variadic"))
            },
            jsImport = get("module")?.let { JsImportModel(it as String, text("export")) },
            visibility = KModifier.valueOf(text("visibility")),
            methods = parts("methods").map { m ->
                ExposedMethodModel(m.text("name"), m.text("wire"), m.parts("arguments").map { p ->
                    ExposedParameterModel(p.text("name"), p.type("type"), p.flag("optional"))
                }, m.type("returns"), m.flag("variadic"))
            },
            exposedProperties = parts("properties").map { p ->
                ExposedPropertyModel(p.text("name"), p.text("wire"), p.type("type"), p.flag("mutable"))
            },
            hasInstance = flag("instance"), slotNames = strings("slots"),
            scopedSlots = parts("scoped").map { s ->
                SlotModel(s.text("name"), s.parts("fields").map { p ->
                    SlotPropertyModel(p.text("name"), p.text("wire"), p.type("type"))
                })
            },
            typeParameters = strings("parameters").mapIndexed { i,name ->
                val raw = (get("bounds") as? List<*>)?.getOrNull(i) as? List<*>
                @Suppress("UNCHECKED_CAST")
                val bounds = raw.orEmpty().map { decodeType(it as Fields) }.filterNot { it==ANY.copy(nullable=true) }
                TypeVariableName(name,bounds)
            },
        )
    }
}
