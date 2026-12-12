package com.IceCreamQAQ.KVUE.ksp

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.getConstructors
import com.google.devtools.ksp.getVisibility
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDynamicReference
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.KSTypeArgument
import com.google.devtools.ksp.symbol.KSTypeParameter
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.symbol.Nullability
import com.google.devtools.ksp.symbol.Visibility
import com.google.devtools.ksp.validate
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.Dynamic
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.toTypeName
import com.squareup.kotlinpoet.ksp.toTypeParameterResolver
import com.squareup.kotlinpoet.TypeVariableName
import com.IceCreamQAQ.KVUE.codegen.ComponentCodegen
import com.IceCreamQAQ.KVUE.codegen.ComponentModel
import com.IceCreamQAQ.KVUE.codegen.PropModel
import com.IceCreamQAQ.KVUE.codegen.EventModel
import com.IceCreamQAQ.KVUE.codegen.JsImportModel
import com.IceCreamQAQ.KVUE.codegen.validEventName
import com.IceCreamQAQ.KVUE.codegen.ExposedMethodModel
import com.IceCreamQAQ.KVUE.codegen.ExposedParameterModel
import com.IceCreamQAQ.KVUE.codegen.ExposedPropertyModel
import com.IceCreamQAQ.KVUE.codegen.SlotModel
import com.IceCreamQAQ.KVUE.codegen.SlotPropertyModel

class ComponentProcessorProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        ComponentProcessor(environment.codeGenerator, environment.logger, environment.options["kvue.outputSubdirectory"])
}

private class ComponentProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val outputSubdirectory: String?,
) : SymbolProcessor {
    private val processed = mutableSetOf<String>()

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val deferred = mutableListOf<KSAnnotated>()
        (resolver.getSymbolsWithAnnotation(COMPONENT_ANNOTATION) +
            resolver.getSymbolsWithAnnotation(JS_COMPONENT_ANNOTATION)).forEach { symbol ->
            val component = symbol as? KSClassDeclaration ?: return@forEach
            val qualifiedName = component.qualifiedName?.asString() ?: return@forEach
            if (qualifiedName in processed) return@forEach
            // Only the generated contract needs to be resolvable here. KSP considers some valid
            // Kotlin/JS dynamic implementation members unresolved; the Kotlin compiler checks them.
            if (!component.validate(predicate = { _, node ->
                    when (node) {
                        is KSPropertyDeclaration -> node.annotation(PROP_ANNOTATION) != null || node.annotation(EMIT_ANNOTATION) != null || node.annotation(EXPOSE_ANNOTATION) != null ||
                            (node.parentDeclaration?.annotation("com.IceCreamQAQ.KVUE.annotation.Slot") != null && node.type.element !is KSDynamicReference)
                        is KSFunctionDeclaration -> node.simpleName.asString() == "<init>" || node.annotation(EXPOSE_ANNOTATION) != null
                        is KSClassDeclaration -> node == component || node.annotation("com.IceCreamQAQ.KVUE.annotation.Slot") != null
                        else -> true
                    }
                }, enableNewFeatures = false)) {
                deferred += component
                return@forEach
            }
            processed += qualifiedName
            val model = readComponent(component, resolver) ?: return@forEach
            generate(model)
        }
        return deferred
    }

    @OptIn(com.google.devtools.ksp.KspExperimental::class)
    private fun readComponent(component: KSClassDeclaration, resolver: Resolver): ParsedComponent? {
        var valid = true
        fun reject(message: String, node: KSNode = component) {
            logger.error("KVUE: $message", node)
            valid = false
        }

        val jsAnnotation = component.annotation(JS_COMPONENT_ANNOTATION)
        val jsImport = jsAnnotation?.let {
            JsImportModel(it.argument("module") as String, it.argument("exportName") as String)
        }
        if (jsImport != null && component.annotation(COMPONENT_ANNOTATION) != null) {
            reject("Use either @VueComponent or @JsComponent, not both.")
        }
        if (jsImport != null && (jsImport.module.isBlank() || jsImport.exportName.isBlank())) {
            reject("@JsComponent requires a non-empty module and exportName.")
        }

        if (jsImport != null) {
            if (component.classKind != ClassKind.INTERFACE || component.parentDeclaration != null) {
                reject("@JsComponent requires a top-level interface.")
            }
            if (component.typeParameters.any { p -> p.bounds.any { it.resolve().let { b ->
                    b.declaration.qualifiedName?.asString() != "kotlin.Any" || !b.isMarkedNullable
                } } }) {
                reject("@JsComponent only supports unconstrained type parameters.")
            }
        } else {
            if (component.classKind != ClassKind.CLASS || component.parentDeclaration != null ||
                Modifier.ABSTRACT in component.modifiers || Modifier.SEALED in component.modifiers || component.typeParameters.isNotEmpty()
            ) {
                reject("@VueComponent requires a concrete, top-level class without type parameters.")
            }
        }
        if (component.getVisibility() !in setOf(Visibility.PUBLIC, Visibility.INTERNAL)) {
            reject("A generated component must be public or internal.")
        }
        if (jsImport == null && component.getAllSuperTypes().none { it.declaration.qualifiedName?.asString() == "com.IceCreamQAQ.KVUE.Component" }) {
            reject("@VueComponent classes must extend com.IceCreamQAQ.KVUE.Component.")
        }
        if (jsImport == null && component.getConstructors().none {
                it.getVisibility() in setOf(Visibility.PUBLIC, Visibility.INTERNAL) &&
                    it.parameters.all { parameter -> parameter.hasDefault || parameter.isVararg }
            }
        ) {
            reject("The component needs an accessible constructor callable without arguments.")
        }
        if (!valid) return null

        val className = component.toClassName()
        val typeParameters = component.typeParameters.map { TypeVariableName(it.name.asString()) }
        val typeResolver = component.typeParameters.toTypeParameterResolver()
        for (suffix in listOf("Vue", "Node", "Instance")) {
            val generatedName = ClassName(className.packageName, className.simpleName + suffix)
            if (resolver.getClassDeclarationByName(resolver.getKSNameFromString(generatedName.canonicalName)) != null) {
                reject("Generated name '${generatedName.canonicalName}' is already declared.")
            }
        }
        val conflictingFunction = resolver.getDeclarationsFromPackage(className.packageName)
            .filterIsInstance<KSFunctionDeclaration>()
            .any { declaration ->
                declaration.simpleName.asString() == className.simpleName &&
                    declaration.extensionReceiver?.resolve()?.declaration?.qualifiedName?.asString() == "com.IceCreamQAQ.KVUE.vdom.RenderGroup"
            }
        if (conflictingFunction) reject("A RenderGroup.${className.simpleName} extension is already declared.")

        val memberSources = mutableMapOf<String, KSPropertyDeclaration>()
        val props = mutableListOf<PropModel>()
        val events = mutableListOf<EventModel>()
        val exposedProperties = mutableListOf<ExposedPropertyModel>()
        val methods = mutableListOf<ExposedMethodModel>()
        val declarations = (sequenceOf(component.asStarProjectedType()) + component.getAllSuperTypes())
            .map { it.expandAliases(resolver) }
            .flatMap { ownerType ->
                (ownerType.declaration as? KSClassDeclaration)?.declarations
                    ?.filterIsInstance<KSPropertyDeclaration>()
                    ?.map { it to ownerType }.orEmpty()
            }
            .distinctBy { it.first.simpleName.asString() }
            .sortedBy { it.first.simpleName.asString() }
            .toList()
        for ((property, ownerType) in declarations) {
            memberSources[property.simpleName.asString()] = property
            val propAnnotation = property.annotation(PROP_ANNOTATION)
            val emitAnnotation = property.annotation(EMIT_ANNOTATION)
            val exposeAnnotation = property.annotation(EXPOSE_ANNOTATION)
            if (exposeAnnotation != null) {
                if (propAnnotation != null || emitAnnotation != null) {
                    reject("@Expose cannot be combined with @Prop or @Emit.", property)
                    continue
                }
                if (property.extensionReceiver != null || property.getVisibility() !in setOf(Visibility.PUBLIC, Visibility.INTERNAL) ||
                    (property.isMutable && property.setter?.modifiers?.any { it == Modifier.PRIVATE || it == Modifier.PROTECTED } == true)) {
                    reject("@Expose requires an accessible property and setter.", property)
                    continue
                }
                val name = property.simpleName.asString()
                exposedProperties += ExposedPropertyModel(name,
                    (exposeAnnotation.argument("name") as? String).orEmpty().ifEmpty { name },
                    property.asMemberOf(ownerType).toTypeName(), property.isMutable)
                continue
            }
            if (propAnnotation == null && emitAnnotation == null) continue
            if (propAnnotation != null && emitAnnotation != null) {
                reject("A property cannot be both @Prop and @Emit.", property)
                continue
            }
            if (property.isMutable || (jsImport == null && !property.isDelegated())) {
                reject("@Prop and @Emit require a delegated val, using property(...) or event().", property)
                continue
            }
            val declaredType = if (typeParameters.isNotEmpty() && property.parentDeclaration == component)
                property.type.resolve() else property.asMemberOf(ownerType)
            if (declaredType.isError) {
                reject("Cannot resolve the type of '${property.simpleName.asString()}' in this component.", property)
                continue
            }
            val type = declaredType.expandAliases(resolver)
            val variadic = (propAnnotation ?: emitAnnotation)!!.argument("variadic") as? Boolean ?: false
            if (variadic && jsImport == null) {
                reject("Variadic JS callbacks are only supported on @JsComponent schemas.", property)
                continue
            }
            if (variadic && (!type.isFunctionType || type.arguments.size != 2 ||
                    type.arguments.first().type?.resolve()?.declaration?.qualifiedName?.asString() != "kotlin.Array")
            ) {
                reject("A variadic JS callback must take one Array<Any?> argument.", property)
                continue
            }
            if (propAnnotation != null) {
                val listener = propAnnotation.argument("listener") == true
                if (listener && (jsImport == null || variadic || !type.isFunctionType || type.isMarkedNullable ||
                        type.isSuspendFunctionType || type.annotations.any {
                            it.annotationType.resolve().declaration.qualifiedName?.asString() == "kotlin.ExtensionFunctionType"
                        } || type.arguments.lastOrNull()?.type?.resolve() != resolver.builtIns.unitType)) {
                    reject("A JS listener prop must be a non-null function returning Unit.", property)
                    continue
                }
                val name = property.simpleName.asString()
                props += PropModel(
                    name,
                    (propAnnotation.argument("name") as? String).orEmpty().ifEmpty { name },
                    declaredType.toTypeName(typeResolver),
                    type.nullability == Nullability.NULLABLE,
                    propAnnotation.argument("required") as? Boolean ?: false,
                    variadic,
                    listener,
                    (propAnnotation.argument("domain") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                )
                continue
            }

            if (!type.isFunctionType || type.isSuspendFunctionType || type.isMarkedNullable ||
                type.annotations.any { it.annotationType.resolve().declaration.qualifiedName?.asString() == "kotlin.ExtensionFunctionType" }
            ) {
                reject("@Emit requires a non-null, non-suspend function type without a receiver.", property)
                continue
            }
            val arguments = type.arguments.map { it.type?.resolve() }
            if (arguments.isEmpty() || arguments.any { it == null } ||
                arguments.last()?.declaration?.qualifiedName?.asString() != "kotlin.Unit" ||
                arguments.last()?.isMarkedNullable == true
            ) {
                reject("@Emit functions must return Unit and have concrete argument types.", property)
                continue
            }
            val propertyName = property.simpleName.asString()
            val eventName = (emitAnnotation!!.argument("name") as? String).orEmpty().ifEmpty { propertyName }
            if (!validEventName(eventName)) {
                reject("Event names must consist of letters, digits or underscores, separated by '-' or ':'.", property)
                continue
            }
            events += EventModel(
                propertyName,
                eventName,
                arguments.dropLast(1).map { it!!.toTypeName(typeResolver) },
                variadic,
            )
        }

        val exposedFunctions = component.getAllFunctions().filter { it.annotation(EXPOSE_ANNOTATION) != null }.toList()
        for (function in exposedFunctions) {
            val annotation = function.annotation(EXPOSE_ANNOTATION)!!
            val name = function.simpleName.asString()
            val variadic = annotation.argument("variadic") as? Boolean ?: false
            if (function.getVisibility() !in setOf(Visibility.PUBLIC, Visibility.INTERNAL) ||
                function.typeParameters.isNotEmpty() || function.extensionReceiver != null ||
                Modifier.SUSPEND in function.modifiers || function.parameters.any { it.isVararg || it.hasDefault } ||
                (variadic && jsImport == null)) {
                reject("@Expose requires an accessible, non-generic, non-suspend method without receiver, varargs or default parameters. Use a dedicated wrapper method.", function)
                continue
            }
            val signature = function.asMemberOf(component.asStarProjectedType())
            val parameterTypes = signature.parameterTypes
            if (signature.isError || signature.returnType == null || parameterTypes.any { it == null }) {
                reject("Cannot resolve exposed method '$name'.", function)
                continue
            }
            if (variadic && (parameterTypes.size != 1 || parameterTypes.single()?.declaration?.qualifiedName?.asString() != "kotlin.Array")) {
                reject("Variadic exposed JS methods must take one Array<Any?>.", function)
                continue
            }
            val parameters = function.parameters.mapIndexed { index, parameter ->
                val optional = parameter.annotation(JS_OPTIONAL_ANNOTATION) != null
                if (optional && jsImport == null) reject("@JsOptional is only supported on imported JS schemas.", function)
                ExposedParameterModel(parameter.name?.asString() ?: "arg$index", parameterTypes[index]!!.toTypeName(), optional)
            }
            methods += ExposedMethodModel(name, (annotation.argument("name") as? String).orEmpty().ifEmpty { name },
                parameters, signature.returnType!!.toTypeName(), variadic)
        }

        val parameterNames = mutableSetOf("key", "content")
        props.forEach {
            if (!parameterNames.add(it.name)) reject("DSL parameter '${it.name}' conflicts with another parameter or reserved name.", memberSources[it.name] ?: component)
        }
        val eventNames = mutableSetOf<String>()
        events.forEach {
            if (!parameterNames.add(it.parameterName)) reject("DSL parameter '${it.parameterName}' conflicts with a prop or another event.", memberSources[it.propertyName] ?: component)
            if (!eventNames.add(it.eventName)) reject("Event '${it.eventName}' is declared more than once.", memberSources[it.propertyName] ?: component)
        }
        if (!valid) return null
        val slotOwners = (sequenceOf(component) + component.getAllSuperTypes().map { it.declaration }).toList()
        val slotNames = slotOwners.flatMap { owner ->
            (owner.annotation("com.IceCreamQAQ.KVUE.annotation.SlotNames")?.argument("value") as? List<*>).orEmpty().filterIsInstance<String>()
        }.distinct()
        if (slotNames.any(String::isBlank)) reject("Slot names cannot be empty.")
        val scopedSlots = linkedMapOf<String, SlotModel>()
        val slotSources = mutableListOf<KSFile>()
        for (owner in slotOwners.filterIsInstance<KSClassDeclaration>()) {
            val declaredNames = mutableSetOf<String>()
            for (schema in owner.declarations.filterIsInstance<KSClassDeclaration>()) {
                val annotation = schema.annotation("com.IceCreamQAQ.KVUE.annotation.Slot") ?: continue
                val name = annotation.argument("name") as String
                if (name.isBlank() || !declaredNames.add(name)) reject("Slot names must be non-empty and unique within a component.", schema)
                if (schema.classKind != ClassKind.INTERFACE ||
                    schema.typeParameters.map { it.name.asString() } != typeParameters.map { it.name } ||
                    schema.getVisibility() !in setOf(Visibility.PUBLIC, Visibility.INTERNAL)) {
                    reject("@Slot requires an accessible nested interface with the component's type parameters.", schema)
                    continue
                }
                if (name in scopedSlots) continue
                schema.containingFile?.let(slotSources::add)
                val fields = schema.getAllProperties().sortedBy { it.simpleName.asString() }.map { property ->
                    if (property.isMutable || property.extensionReceiver != null ||
                        property.getVisibility() !in setOf(Visibility.PUBLIC, Visibility.INTERNAL)) {
                        reject("Slot props must be accessible vals without a receiver.", property)
                    }
                    property.containingFile?.let(slotSources::add)
                    val fieldName = property.simpleName.asString()
                    val wireName = (property.annotation("com.IceCreamQAQ.KVUE.annotation.SlotProp")?.argument("name") as? String) ?: fieldName
                    val type = if (property.type.element is KSDynamicReference) Dynamic
                        else if (typeParameters.isNotEmpty()) property.type.resolve().toTypeName(typeResolver)
                        else property.asMemberOf(schema.asStarProjectedType()).toTypeName()
                    SlotPropertyModel(fieldName, wireName, type)
                }.toList()
                if (fields.map { it.wireName }.distinct().size != fields.size) reject("Duplicate slot prop name.", schema)
                scopedSlots[name] = SlotModel(name, fields)
            }
        }
        val model = ComponentModel(className, props.sortedBy { !it.required }, events, jsImport,
            if (component.getVisibility() == Visibility.INTERNAL) KModifier.INTERNAL else KModifier.PUBLIC,
            methods, exposedProperties, jsAnnotation?.argument("hasInstance") as? Boolean ?: true, slotNames, scopedSlots.values.toList(), typeParameters)
        model.bindingNameConflicts().forEach { reject("Binding parameter '$it' conflicts with an existing DSL parameter.") }
        model.exposedNameConflicts().forEach { reject("Exposed member '$it' conflicts with another member or a reserved instance API.") }
        if (!model.hasInstance && (methods.isNotEmpty() || exposedProperties.isNotEmpty())) reject("Functional components have no public component instance.")
        if (!valid) return null
        return ParsedComponent(
            model,
            (slotSources + slotOwners.map { it.containingFile } + declarations.map { it.first.containingFile } + exposedFunctions.map { it.containingFile }).filterNotNull().distinct().toTypedArray(),
        )
    }

    private fun generate(parsed: ParsedComponent) {
        require(outputSubdirectory == null || outputSubdirectory == "__kvue__") { "Unsupported KVUE output subdirectory" }
        ComponentCodegen.generate(parsed.model).forEach { file ->
            val dependencies = Dependencies(false, *parsed.origins)
            val output = if (outputSubdirectory == null) {
                codeGenerator.createNewFile(dependencies, file.packageName, file.name)
            } else {
                val path = listOf(outputSubdirectory, file.packageName.replace('.', '/'), file.name)
                    .filter { it.isNotEmpty() }.joinToString("/")
                codeGenerator.createNewFileByPath(dependencies, path, "kt")
            }
            output.bufferedWriter().use { file.writeTo(it) }
        }
    }
}

private data class ParsedComponent(val model: ComponentModel, val origins: Array<KSFile>)
private fun KSAnnotated.annotation(name: String): KSAnnotation? =
    annotations.firstOrNull { it.annotationType.resolve().declaration.qualifiedName?.asString() == name }

private fun KSAnnotation.argument(name: String): Any? = arguments.firstOrNull { it.name?.asString() == name }?.value

/** Expand aliases for semantic checks while retaining their public names in prop signatures. */
private fun KSType.expandAliases(
    resolver: Resolver,
    substitutions: Map<KSTypeParameter, KSTypeArgument> = emptyMap(),
): KSType {
    val parameter = declaration as? KSTypeParameter
    val replacement = substitutions[parameter]?.type?.resolve()
    if (replacement != null && replacement != this) {
        val expanded = replacement.expandAliases(resolver, substitutions)
        return if (isMarkedNullable) expanded.makeNullable() else expanded
    }
    val expandedArguments = arguments.map { argument ->
        val argumentType = argument.type?.resolve() ?: return@map argument
        val replacementArgument = substitutions[argumentType.declaration as? KSTypeParameter]
        if (replacementArgument != null && replacementArgument.type == null) return@map replacementArgument
        resolver.getTypeArgument(
            resolver.createKSTypeReferenceFromKSType(argumentType.expandAliases(resolver, substitutions)),
            argument.variance,
        )
    }
    val alias = declaration as? KSTypeAlias
    val expanded = if (alias != null) {
        alias.type.resolve().expandAliases(resolver, substitutions + alias.typeParameters.zip(expandedArguments))
    } else {
        if (expandedArguments.isEmpty()) this else replace(expandedArguments)
    }
    return if (isMarkedNullable) expanded.makeNullable() else expanded
}

private const val COMPONENT_ANNOTATION = "com.IceCreamQAQ.KVUE.annotation.VueComponent"
private const val JS_COMPONENT_ANNOTATION = "com.IceCreamQAQ.KVUE.annotation.JsComponent"
private const val PROP_ANNOTATION = "com.IceCreamQAQ.KVUE.annotation.Prop"
private const val EMIT_ANNOTATION = "com.IceCreamQAQ.KVUE.annotation.Emit"
private const val EXPOSE_ANNOTATION = "com.IceCreamQAQ.KVUE.annotation.Expose"
private const val JS_OPTIONAL_ANNOTATION = "com.IceCreamQAQ.KVUE.annotation.JsOptional"
