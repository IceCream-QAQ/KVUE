@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class)

package com.IceCreamQAQ.KVUE.idea

import com.intellij.psi.PsiElement
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.SmartPsiElementPointer
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.Dynamic
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LambdaTypeName
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.STAR
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.WildcardTypeName
import com.IceCreamQAQ.KVUE.codegen.*
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.symbols.*
import org.jetbrains.kotlin.analysis.api.types.*
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.types.Variance

internal data class EditorComponent(
    val model: ComponentModel,
    val origin: SmartPsiElementPointer<out PsiElement>,
    val members: Map<String, SmartPsiElementPointer<out PsiElement>>,
)

/** Called only from a background smart read action, never from a resolve extension callback. */
internal object KotlinComponentReader {
    fun read(declaration: KtClass): EditorComponent? = analyze(declaration) {
        val symbol = declaration.symbol as? KaNamedClassSymbol ?: return@analyze null
        val vue = symbol.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.VueComponent" }
        val js = symbol.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.JsComponent" }
        if (vue == null && js == null) return@analyze null
        require(vue == null || js == null) { "Use either @VueComponent or @JsComponent." }
        require(declaration.parent is KtFile) { "Components must be top-level." }
        val parameters = symbol.typeParameters.map { TypeVariableName(it.name.asString()) }
        require(symbol.visibility in setOf(KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL)) { "Components must be public or internal." }
        val jsImport = js?.let { JsImportModel(it.string("module"), it.string("exportName", "default")) }
        if (jsImport != null) {
            require(declaration.isInterface() && jsImport.module.isNotBlank() && jsImport.exportName.isNotBlank()) { "@JsComponent requires an interface and a non-empty import." }
            require(symbol.typeParameters.all { parameter -> parameter.upperBounds.all { it == builtinTypes.nullableAny } }) {
                "@JsComponent only supports unconstrained type parameters."
            }
        } else {
            require(parameters.isEmpty()) { "@VueComponent requires a non-generic class." }
            require(!declaration.isInterface() && !declaration.hasModifier(KtTokens.ABSTRACT_KEYWORD) && !declaration.hasModifier(KtTokens.SEALED_KEYWORD)) { "@VueComponent requires a concrete class." }
            require(symbol.defaultType.allSupertypes.any { (it as? KaClassType)?.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.Component" }) { "@VueComponent must extend com.IceCreamQAQ.KVUE.Component." }
            require(symbol.declaredMemberScope.constructors.any { constructor ->
                constructor.visibility in setOf(KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL) &&
                    constructor.valueParameters.all { it.hasDefaultValue || it.isVararg }
            }) { "Component constructor must be callable without arguments." }
        }
        val props = mutableListOf<PropModel>()
        val events = mutableListOf<EventModel>()
        val methods = mutableListOf<ExposedMethodModel>()
        val exposedProperties = mutableListOf<ExposedPropertyModel>()
        val navigation = mutableMapOf<String, SmartPsiElementPointer<out PsiElement>>()
        val pointerManager = SmartPointerManager.getInstance(declaration.project)
        val signatures = (sequenceOf(symbol.defaultType) + symbol.defaultType.allSupertypes)
            .flatMap { ownerType ->
                val classType = ownerType as? KaClassType ?: return@flatMap emptySequence()
                val owner = classType.symbol as? KaNamedClassSymbol ?: return@flatMap emptySequence()
                val substitutions = owner.typeParameters.zip(classType.typeArguments).associate { (parameter, argument) ->
                    parameter to requireNotNull(argument.type) { "Inherited component type must be concrete." }
                }
                val substitutor = createSubstitutor(substitutions)
                owner.declaredMemberScope.callables.filterIsInstance<KaPropertySymbol>().map { it.substitute(substitutor) }
            }
            .distinctBy { it.name.asString() }
            .sortedBy { it.name.asString() }
        for (signature in signatures) {
            val property = signature.symbol
            val prop = property.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.Prop" }
            val emit = property.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.Emit" }
            val expose = property.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.Expose" }
            if (expose != null) {
                require(prop == null && emit == null) { "@Expose cannot be combined with @Prop or @Emit." }
                require(property.receiverParameter == null && property.visibility in setOf(KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL) &&
                    (property.isVal || property.setter?.visibility in setOf(KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL))) {
                    "@Expose requires an accessible property and setter."
                }
                val name = signature.name.asString()
                exposedProperties += ExposedPropertyModel(name, expose.string("name").ifEmpty { name },
                    toPoet(signature.returnType), !property.isVal)
                property.psi?.let { navigation[name] = pointerManager.createSmartPsiElementPointer(it) }
                continue
            }
            if (prop == null && emit == null) continue
            require(prop == null || emit == null) { "A property cannot be both @Prop and @Emit." }
            val source = property.psi as? KtProperty
            require(property.isVal && (jsImport != null || source?.hasDelegate() == true)) { "Props and emits require delegated vals." }
            val name = signature.name.asString()
            val type = signature.returnType
            val variadic = (prop ?: emit)!!.boolean("variadic")
            val function = type as? KaFunctionType
            require(!variadic || (jsImport != null && function?.parameterTypes?.size == 1 &&
                (function.parameterTypes.single() as? KaClassType)?.classId?.asFqNameString() == "kotlin.Array")) { "Variadic callbacks require a single array argument on @JsComponent." }
            val nullable = type.isNullable
            if (prop != null) {
                val listener = prop.boolean("listener")
                require(!listener || (jsImport != null && !variadic && !nullable && function != null &&
                    !function.isSuspend && !function.hasReceiver && function.returnType == builtinTypes.unit)) {
                    "A JS listener prop must be a non-null function returning Unit."
                }
                props += PropModel(name, prop.string("name").ifEmpty { name }, toPoet(type), nullable, prop.boolean("required"), variadic,
                    listener, prop.strings("domain"))
                source?.let { navigation[name] = pointerManager.createSmartPsiElementPointer(it) }
            } else {
                require(function != null && !function.isSuspend && !function.isReflectType && !function.hasReceiver && !nullable &&
                    (function.returnType as? KaClassType)?.classId?.asFqNameString() == "kotlin.Unit" &&
                    !function.returnType.isNullable) { "@Emit requires a non-null function returning Unit without a receiver." }
                val eventName = emit!!.string("name").ifEmpty { name }
                require(validEventName(eventName)) { "Unsupported event name: $eventName" }
                val event = EventModel(name, eventName, function.parameterTypes.map { toPoet(it) }, variadic)
                events += event
                source?.let { navigation[event.parameterName] = pointerManager.createSmartPsiElementPointer(it) }
            }
        }
        val functionNames = mutableSetOf<String>()
        for (ownerType in sequenceOf(symbol.defaultType) + symbol.defaultType.allSupertypes) {
            val classType = ownerType as? KaClassType ?: continue
            val owner = classType.symbol as? KaNamedClassSymbol ?: continue
            val substitutor = createSubstitutor(owner.typeParameters.zip(classType.typeArguments)
                .associate { (parameter, argument) -> parameter to requireNotNull(argument.type) })
            for (function in owner.declaredMemberScope.callables.filterIsInstance<KaNamedFunctionSymbol>()) {
                val expose = function.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.Expose" } ?: continue
                val signature = function.substitute(substitutor)
                val name = function.name.asString()
                // An inherited override with the same contract is represented once.
                val identity = name + signature.valueParameters.joinToString { toPoet(it.returnType).toString() }
                if (!functionNames.add(identity)) continue
                val variadic = expose.boolean("variadic")
                require(function.visibility in setOf(KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL) &&
                    function.typeParameters.isEmpty() && function.receiverParameter == null && !function.isSuspend &&
                    function.valueParameters.none { it.isVararg || it.hasDefaultValue } && (!variadic || jsImport != null)) {
                    "@Expose requires an accessible, non-generic, non-suspend method without receiver, varargs or default parameters. Use a dedicated wrapper method."
                }
                val parameters = signature.valueParameters.map { parameter ->
                    val optional = parameter.symbol.annotations.any { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.JsOptional" }
                    require(!optional || jsImport != null) { "@JsOptional is only supported on imported JS schemas." }
                    ExposedParameterModel(parameter.name.asString(), toPoet(parameter.returnType), optional)
                }
                require(!variadic || (parameters.size == 1 &&
                    (signature.valueParameters.single().returnType as? KaClassType)?.classId?.asFqNameString() == "kotlin.Array")) {
                    "Variadic exposed JS methods must take one Array<Any?>."
                }
                methods += ExposedMethodModel(name, expose.string("name").ifEmpty { name }, parameters, toPoet(signature.returnType), variadic)
                function.psi?.let { navigation[name] = pointerManager.createSmartPsiElementPointer(it) }
            }
        }
        val names = mutableSetOf("key", "content")
        require(props.all { names.add(it.name) } && events.all { names.add(it.parameterName) }) { "Conflicting DSL parameter name." }
        require(events.map { it.eventName }.distinct().size == events.size) { "Duplicate event name." }
        val classId = checkNotNull(symbol.classId)
        val slotNames = (sequenceOf(symbol) + symbol.defaultType.allSupertypes.mapNotNull { (it as? KaClassType)?.symbol })
            .flatMap { owner ->
                owner.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.SlotNames" }?.strings("value").orEmpty()
            }.distinct().toList()
        require(slotNames.none(String::isBlank)) { "Slot names cannot be empty." }
        val scopedSlots = linkedMapOf<String, SlotModel>()
        for (owner in sequenceOf(symbol) + symbol.defaultType.allSupertypes.mapNotNull { (it as? KaClassType)?.symbol as? KaNamedClassSymbol }) {
            val declaredNames = mutableSetOf<String>()
            for (schema in owner.combinedDeclaredMemberScope.classifiers.filterIsInstance<KaNamedClassSymbol>()) {
                val annotation = schema.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.Slot" } ?: continue
                val name = annotation.string("name")
                require(name.isNotBlank() && declaredNames.add(name)) { "Slot names must be non-empty and unique within a component." }
                require(schema.classKind == KaClassKind.INTERFACE &&
                    schema.typeParameters.map { it.name.asString() } == parameters.map { it.name } &&
                    schema.visibility in setOf(KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL)) {
                    "@Slot requires an accessible nested interface with the component's type parameters."
                }
                if (name in scopedSlots) continue
                schema.psi?.let { navigation["slot:$name"] = pointerManager.createSmartPsiElementPointer(it) }
                val fields = (sequenceOf(schema.defaultType) + schema.defaultType.allSupertypes).flatMap { ownerType ->
                    val type = ownerType as? KaClassType ?: return@flatMap emptySequence()
                    val fieldOwner = type.symbol as? KaNamedClassSymbol ?: return@flatMap emptySequence()
                    val substitutor = createSubstitutor(fieldOwner.typeParameters.zip(type.typeArguments)
                        .associate { (parameter, argument) -> parameter to requireNotNull(argument.type) })
                    fieldOwner.declaredMemberScope.callables.filterIsInstance<KaPropertySymbol>().map { it.substitute(substitutor) }
                }.distinctBy { it.name.asString() }.sortedBy { it.name.asString() }.map { signature ->
                    val property = signature.symbol
                    require(property.isVal && property.receiverParameter == null &&
                        property.visibility in setOf(KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL)) {
                        "Slot props must be accessible vals without a receiver."
                    }
                    val field = signature.name.asString()
                    val wire = property.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.SlotProp" }?.string("name") ?: field
                    property.psi?.let { navigation["slot:$name:$field"] = pointerManager.createSmartPsiElementPointer(it) }
                    SlotPropertyModel(field, wire, toPoet(signature.returnType))
                }.toList()
                require(fields.map { it.wireName }.distinct().size == fields.size) { "Duplicate slot prop name." }
                scopedSlots[name] = SlotModel(name, fields)
            }
        }
        val model = ComponentModel(ClassName(classId.packageFqName.asString(), classId.shortClassName.asString()),
            props.sortedBy { !it.required }, events, jsImport,
            if (symbol.visibility == KaSymbolVisibility.INTERNAL) KModifier.INTERNAL else KModifier.PUBLIC,
            methods, exposedProperties, js?.boolean("hasInstance", true) ?: true, slotNames, scopedSlots.values.toList(), parameters)
        require(model.bindingNameConflicts().isEmpty()) { "Conflicting binding parameter names: ${model.bindingNameConflicts()}" }
        require(model.exposedNameConflicts().isEmpty()) { "Conflicting exposed member names: ${model.exposedNameConflicts()}" }
        require(model.hasInstance || (methods.isEmpty() && exposedProperties.isEmpty())) { "Functional components have no public component instance." }
        model.bindings.forEach { binding ->
            navigation[binding.prop.name]?.let { pointer -> binding.parameterNames.forEach { navigation[it] = pointer } }
        }
        EditorComponent(
            model,
            pointerManager.createSmartPsiElementPointer(declaration), navigation,
        )
    }

    private fun KaAnnotation.string(name: String, default: String = ""): String =
        ((arguments.find { it.name.asString() == name }?.expression as? KaAnnotationValue.ConstantValue)?.value?.value as? String) ?: default
    private fun KaAnnotation.boolean(name: String, default: Boolean = false): Boolean =
        ((arguments.find { it.name.asString() == name }?.expression as? KaAnnotationValue.ConstantValue)?.value?.value as? Boolean) ?: default
    private fun KaAnnotation.strings(name: String): List<String> =
        (arguments.find { it.name.asString() == name }?.expression as? KaAnnotationValue.ArrayValue)?.values.orEmpty()
            .mapNotNull { ((it as? KaAnnotationValue.ConstantValue)?.value?.value as? String) }

    private fun KaSession.toClassType(type: KaClassType): TypeName {
        val id = type.classId
        val className = ClassName(id.packageFqName.asString(), id.relativeClassName.pathSegments().map { it.asString() })
        val arguments = type.typeArguments.map { projection ->
            val projected = projection.type?.let { toPoet(it) } ?: return@map STAR
            when ((projection as? KaTypeArgumentWithVariance)?.variance) {
                Variance.IN_VARIANCE -> WildcardTypeName.consumerOf(projected)
                Variance.OUT_VARIANCE -> WildcardTypeName.producerOf(projected)
                else -> projected
            }
        }
        return if (arguments.isEmpty()) className else className.parameterizedBy(arguments)
    }

    private fun KaSession.toPoet(type: KaType): TypeName = with(type) {
        require(this !is KaErrorType) { "Component type is not resolved yet." }
        val converted = abbreviation?.let { toClassType(it) } ?: when (this) {
            is KaFunctionType -> if (isReflectType) toClassType(this) else LambdaTypeName.get(receiver = receiverType?.let { toPoet(it) },
                parameters = parameterTypes.map { ParameterSpec.unnamed(toPoet(it)) }, returnType = toPoet(returnType)).copy(suspending = isSuspend)
            is KaClassType -> toClassType(this)
            is KaTypeParameterType -> TypeVariableName(symbol.name.asString())
            is KaDynamicType -> Dynamic
            is KaFlexibleType -> toPoet(upperBound)
            else -> error("Cannot expose an unresolved or non-denotable component type: ${this::class.simpleName}")
        }
        converted.copy(nullable = abbreviation?.isMarkedNullable ?: isMarkedNullable)
    }
}
