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
import com.IceCreamQAQ.KVUE.codegen.ide.ComponentFacts
import com.IceCreamQAQ.KVUE.diagnostics.ComponentDiagnostics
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
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.types.Variance

internal data class EditorComponent(
    val model: ComponentModel,
    val facts: ComponentFacts,
    val sourceName: String,
    val origin: SmartPsiElementPointer<out PsiElement>,
    val members: Map<String, SmartPsiElementPointer<out PsiElement>>,
)

/** Called only from a background smart read action, never from a resolve extension callback. */
internal object KotlinComponentReader {
    fun renderGroupExtension(function: KtNamedFunction): Boolean = analyze(function) {
        val receiver = function.symbol.receiverParameter?.returnType as? KaClassType
        receiver?.classId?.asFqNameString() == ComponentDiagnostics.RENDER_GROUP
    }

    fun read(declaration: KtClass): EditorComponent? = analyze(declaration) {
        val symbol = declaration.symbol as? KaNamedClassSymbol ?: return@analyze null
        val vue = symbol.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.VueComponent" }
        val js = symbol.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.JsComponent" }
        if (vue == null && js == null) return@analyze null
        val parameters = symbol.typeParameters.map { parameter ->
            TypeVariableName(parameter.name.asString(), parameter.upperBounds
                .filterNot { it == builtinTypes.nullableAny }.map { toPoet(it) })
        }
        val jsImport = js?.let { JsImportModel(it.string("module"), it.string("exportName", "default")) }
        val facts = ComponentFacts(vue = vue != null, topLevel = declaration.parent is KtFile,
            visibility = symbol.visibility.name, isInterface = declaration.isInterface(), isClass = symbol.classKind == KaClassKind.CLASS,
            isAbstract = declaration.hasModifier(KtTokens.ABSTRACT_KEYWORD), sealed = declaration.hasModifier(KtTokens.SEALED_KEYWORD),
            bounded = symbol.typeParameters.any { parameter -> parameter.upperBounds.any { it != builtinTypes.nullableAny && it != builtinTypes.any } },
            supertypes = symbol.defaultType.allSupertypes.mapNotNull { (it as? KaClassType)?.classId?.asFqNameString() }.toList(),
            noArgConstructors = symbol.declaredMemberScope.constructors.filter { constructor ->
                constructor.valueParameters.all { it.hasDefaultValue || it.isVararg }
            }.map { it.visibility.name }.toList())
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
            if (prop == null && emit == null && expose == null) continue
            val source = property.psi as? KtProperty
            val name = signature.name.asString()
            val type = signature.returnType
            val function = type as? KaFunctionType
            val variadic = (prop ?: emit)?.boolean("variadic") == true
            val listener = prop?.boolean("listener") == true
            val nullable = type.isNullable
            facts.property(name, prop = prop != null, emit = emit != null, expose = expose != null,
                visibility = property.visibility.name, setter = property.setter?.visibility?.name,
                receiver = property.receiverParameter != null, isVal = property.isVal, delegated = source?.hasDelegate() == true,
                variadic = variadic, listener = listener, nullable = nullable, function = function != null,
                suspend = function?.isSuspend == true, reflect = function?.isReflectType == true,
                functionReceiver = function?.hasReceiver == true, returnsUnit = function?.returnType == builtinTypes.unit,
                parameters = function?.parameterTypes.orEmpty().map { (it as? KaClassType)?.classId?.asFqNameString() })
            if (expose != null) {
                exposedProperties += ExposedPropertyModel(name, expose.string("name").ifEmpty { name }, toPoet(type), !property.isVal)
                property.psi?.let { navigation[name] = pointerManager.createSmartPsiElementPointer(it) }
            } else if (prop != null) {
                props += PropModel(name, prop.string("name").ifEmpty { name }, toPoet(type), nullable, prop.boolean("required"), variadic,
                    listener, prop.strings("domain"))
                source?.let { navigation[name] = pointerManager.createSmartPsiElementPointer(it) }
            } else {
                val eventName = checkNotNull(emit).string("name").ifEmpty { name }
                val event = EventModel(name, eventName, function?.parameterTypes.orEmpty().map { toPoet(it) }, variadic)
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
                facts.exposedMethod(function.visibility.name, generic = function.typeParameters.isNotEmpty(),
                    receiver = function.receiverParameter != null, suspend = function.isSuspend,
                    vararg = function.valueParameters.any { it.isVararg }, defaults = function.valueParameters.any { it.hasDefaultValue },
                    parameters = signature.valueParameters.map { (it.returnType as? KaClassType)?.classId?.asFqNameString() })
                val parameters = signature.valueParameters.map { parameter ->
                    val optional = parameter.symbol.annotations.any { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.JsOptional" }
                    ExposedParameterModel(parameter.name.asString(), toPoet(parameter.returnType), optional)
                }
                methods += ExposedMethodModel(name, expose.string("name").ifEmpty { name }, parameters, toPoet(signature.returnType), variadic)
                function.psi?.let { navigation[name] = pointerManager.createSmartPsiElementPointer(it) }
            }
        }
        val classId = checkNotNull(symbol.classId)
        val slotNames = (sequenceOf(symbol) + symbol.defaultType.allSupertypes.mapNotNull { (it as? KaClassType)?.symbol })
            .flatMap { owner ->
                owner.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.SlotNames" }?.strings("value").orEmpty()
            }.distinct().toList()
        val scopedSlots = linkedMapOf<String, SlotModel>()
        val owners = sequenceOf(symbol) + symbol.defaultType.allSupertypes.mapNotNull { (it as? KaClassType)?.symbol as? KaNamedClassSymbol }
        for ((index, owner) in owners.withIndex()) {
            for (schema in owner.combinedDeclaredMemberScope.classifiers.filterIsInstance<KaNamedClassSymbol>()) {
                val annotation = schema.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.Slot" } ?: continue
                val name = annotation.string("name")
                facts.slot(index, name, schema.classKind == KaClassKind.INTERFACE, schema.visibility.name,
                    schema.typeParameters.map { it.name.asString() })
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
                    facts.slotField(property.isVal, property.receiverParameter != null, property.visibility.name)
                    val field = signature.name.asString()
                    val wire = property.annotations.find { it.classId?.asFqNameString() == "com.IceCreamQAQ.KVUE.annotation.SlotProp" }?.string("name") ?: field
                    property.psi?.let { navigation["slot:$name:$field"] = pointerManager.createSmartPsiElementPointer(it) }
                    SlotPropertyModel(field, wire, toPoet(signature.returnType))
                }.toList()
                scopedSlots[name] = SlotModel(name, fields)
            }
        }
        val model = ComponentModel(ClassName(classId.packageFqName.asString(), classId.shortClassName.asString()),
            props.sortedBy { !it.required }, events, jsImport,
            if (symbol.visibility == KaSymbolVisibility.INTERNAL) KModifier.INTERNAL else KModifier.PUBLIC,
            methods, exposedProperties, js?.boolean("hasInstance", true) ?: true, slotNames, scopedSlots.values.toList(), parameters)
        model.bindings.forEach { binding ->
            navigation[binding.prop.name]?.let { pointer -> binding.parameterNames.forEach { navigation[it] = pointer } }
        }
        EditorComponent(
            model, facts, declaration.containingKtFile.name,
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
        if (converted === Dynamic) Dynamic else converted.copy(nullable = abbreviation?.isMarkedNullable ?: isMarkedNullable)
    }
}
