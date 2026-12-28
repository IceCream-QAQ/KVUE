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
import com.IceCreamQAQ.KVUE.diagnostics.CallbackFacts
import com.IceCreamQAQ.KVUE.diagnostics.ComponentDiagnostics
import com.IceCreamQAQ.KVUE.diagnostics.DiagnosticSeverity
import com.IceCreamQAQ.KVUE.diagnostics.KvueDiagnostic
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
        fun report(issue: KvueDiagnostic?, node: KSNode = component): Boolean {
            if (issue == null) return false
            when (issue.severity) {
                DiagnosticSeverity.ERROR -> { logger.error(issue.rendered, node); valid = false }
                DiagnosticSeverity.WARNING -> logger.warn(issue.rendered, node)
                DiagnosticSeverity.INFO -> logger.info(issue.rendered, node)
            }
            return issue.severity == DiagnosticSeverity.ERROR
        }

        val jsAnnotation = component.annotation(JS_COMPONENT_ANNOTATION)
        val jsImport = jsAnnotation?.let {
            JsImportModel((it.argument("module") as? String).orEmpty(), it.argument("exportName") as? String ?: "default")
        }
        val typeResolver = component.typeParameters.toTypeParameterResolver()
        val typeParameters = component.typeParameters.map { p ->
            val bounds = p.bounds.map { it.resolve() }.filterNot {
                it.declaration.qualifiedName?.asString() == "kotlin.Any" && it.isMarkedNullable
            }.map { it.toTypeName(typeResolver) }.toList()
            TypeVariableName(p.name.asString(), bounds)
        }
        val rules = ComponentDiagnostics(jsImport?.diagnosticFacts(), typeParameters.map { it.name })
        rules.header(
            vue = component.annotation(COMPONENT_ANNOTATION) != null, topLevel = component.parentDeclaration == null,
            visibility = component.getVisibility().name, isInterface = component.classKind == ClassKind.INTERFACE,
            isClass = component.classKind == ClassKind.CLASS, isAbstract = Modifier.ABSTRACT in component.modifiers,
            sealed = Modifier.SEALED in component.modifiers,
            bounded = component.typeParameters.any { p -> p.bounds.any { it.resolve().let { b ->
                b.declaration.qualifiedName?.asString() != "kotlin.Any" || !b.isMarkedNullable
            } } },
            supertypes = component.getAllSuperTypes().mapNotNull { it.declaration.qualifiedName?.asString() }.toList(),
            noArgConstructors = component.getConstructors().filter { constructor ->
                constructor.parameters.all { it.hasDefault || it.isVararg }
            }.map { it.getVisibility().name }.toList(),
        ).forEach { report(it) }
        if (!valid) return null

        val className = component.toClassName()
        val occupied = ComponentDiagnostics.generatedNames(className.canonicalName).filter { name ->
            resolver.getClassDeclarationByName(resolver.getKSNameFromString(name)) != null
        }
        val conflictingFunction = resolver.getDeclarationsFromPackage(className.packageName)
            .filterIsInstance<KSFunctionDeclaration>()
            .any { declaration ->
                declaration.simpleName.asString() == className.simpleName &&
                    declaration.extensionReceiver?.resolve()?.expandAliases(resolver)?.declaration?.qualifiedName?.asString() ==
                        ComponentDiagnostics.RENDER_GROUP
            }
        rules.collisions(className.canonicalName, occupied, conflictingFunction).forEach { report(it) }

        val memberSources = mutableMapOf<String, KSNode>()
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
            if (propAnnotation == null && emitAnnotation == null && exposeAnnotation == null) continue
            val name = property.simpleName.asString()
            val declaredType = if (typeParameters.isNotEmpty() && property.parentDeclaration == component)
                property.type.resolve() else property.asMemberOf(ownerType)
            val type = if (declaredType.isError) declaredType else declaredType.expandAliases(resolver)
            val variadic = (propAnnotation ?: emitAnnotation)?.argument("variadic") == true
            val listener = propAnnotation?.argument("listener") == true
            val arguments = if (type.isFunctionType || type.isSuspendFunctionType) type.arguments.map { it.type?.resolve() } else null
            val callback = arguments?.let { types ->
                CallbackFacts(suspend = type.isSuspendFunctionType, reflect = false,
                    receiver = type.annotations.any {
                        it.annotationType.resolve().declaration.qualifiedName?.asString() == "kotlin.ExtensionFunctionType"
                    },
                    returnsUnit = types.lastOrNull() == resolver.builtIns.unitType,
                    parameters = types.dropLast(1).map { it?.declaration?.qualifiedName?.asString() },
                    concrete = types.none { it == null })
            }
            val visibility = property.getVisibility().name
            val setter = property.setter?.modifiers?.firstOrNull {
                it == Modifier.PRIVATE || it == Modifier.PROTECTED || it == Modifier.INTERNAL || it == Modifier.PUBLIC
            }?.name ?: visibility
            val issue = rules.property(name, prop = propAnnotation != null, emit = emitAnnotation != null,
                expose = exposeAnnotation != null, visibility = visibility, setter = setter,
                receiver = property.extensionReceiver != null, isVal = !property.isMutable, delegated = property.isDelegated(),
                variadic = variadic, listener = listener, nullable = type.nullability == Nullability.NULLABLE,
                callback = callback, resolved = !declaredType.isError)
            if (report(issue, property)) continue
            when {
                exposeAnnotation != null -> exposedProperties += ExposedPropertyModel(name,
                    (exposeAnnotation.argument("name") as? String).orEmpty().ifEmpty { name },
                    declaredType.toTypeName(typeResolver), property.isMutable)
                propAnnotation != null -> props += PropModel(
                    name,
                    (propAnnotation.argument("name") as? String).orEmpty().ifEmpty { name },
                    declaredType.toTypeName(typeResolver),
                    type.nullability == Nullability.NULLABLE,
                    propAnnotation.argument("required") as? Boolean ?: false,
                    variadic, listener,
                    (propAnnotation.argument("domain") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                )
                else -> events += EventModel(
                    name,
                    (checkNotNull(emitAnnotation).argument("name") as? String).orEmpty().ifEmpty { name },
                    checkNotNull(arguments).dropLast(1).map { checkNotNull(it).toTypeName(typeResolver) },
                    variadic,
                )
            }
        }

        val exposedFunctions = component.getAllFunctions().filter { it.annotation(EXPOSE_ANNOTATION) != null }.toList()
        for (function in exposedFunctions) {
            val annotation = function.annotation(EXPOSE_ANNOTATION)!!
            val name = function.simpleName.asString()
            val variadic = annotation.argument("variadic") as? Boolean ?: false
            memberSources[name] = function
            val signature = function.asMemberOf(component.asStarProjectedType())
            val direct = typeParameters.isNotEmpty() && function.parentDeclaration == component
            val parameterTypes = if (direct) function.parameters.map { it.type.resolve() } else signature.parameterTypes
            val returnType = if (direct) function.returnType?.resolve() else signature.returnType
            val optional = function.parameters.map { it.annotation(JS_OPTIONAL_ANNOTATION) != null }
            val issue = rules.exposedMethod(name, function.getVisibility().name,
                generic = function.typeParameters.isNotEmpty(), receiver = function.extensionReceiver != null,
                suspend = Modifier.SUSPEND in function.modifiers, vararg = function.parameters.any { it.isVararg },
                defaults = function.parameters.any { it.hasDefault }, variadic = variadic, optional = optional.any { it },
                parameters = parameterTypes.map { it?.declaration?.qualifiedName?.asString() },
                resolved = returnType != null && !returnType.isError && parameterTypes.none { it == null || it.isError })
            if (report(issue, function)) continue
            val parameters = function.parameters.mapIndexed { index, parameter ->
                ExposedParameterModel(parameter.name?.asString() ?: "arg$index", parameterTypes[index]!!.toTypeName(typeResolver), optional[index])
            }
            methods += ExposedMethodModel(name, (annotation.argument("name") as? String).orEmpty().ifEmpty { name },
                parameters, returnType!!.toTypeName(typeResolver), variadic)
        }

        val slotOwners = (sequenceOf(component) + component.getAllSuperTypes().map { it.declaration }).toList()
        val slotNames = slotOwners.flatMap { owner ->
            (owner.annotation("com.IceCreamQAQ.KVUE.annotation.SlotNames")?.argument("value") as? List<*>).orEmpty().filterIsInstance<String>()
        }.distinct()
        val scopedSlots = linkedMapOf<String, SlotModel>()
        val slotSources = mutableListOf<KSFile>()
        for ((index, owner) in slotOwners.filterIsInstance<KSClassDeclaration>().withIndex()) {
            for (schema in owner.declarations.filterIsInstance<KSClassDeclaration>()) {
                val annotation = schema.annotation("com.IceCreamQAQ.KVUE.annotation.Slot") ?: continue
                val name = (annotation.argument("name") as? String).orEmpty()
                val issue = rules.slot(index, name, schema.classKind == ClassKind.INTERFACE, schema.getVisibility().name,
                    schema.typeParameters.map { it.name.asString() })
                if (report(issue, schema)) continue
                if (name in scopedSlots) continue
                schema.containingFile?.let(slotSources::add)
                val fields = schema.getAllProperties().sortedBy { it.simpleName.asString() }.map { property ->
                    report(rules.slotField(!property.isMutable, property.extensionReceiver != null, property.getVisibility().name), property)
                    property.containingFile?.let(slotSources::add)
                    val fieldName = property.simpleName.asString()
                    val wireName = (property.annotation("com.IceCreamQAQ.KVUE.annotation.SlotProp")?.argument("name") as? String) ?: fieldName
                    val type = if (property.type.element is KSDynamicReference) Dynamic
                        else if (typeParameters.isNotEmpty()) property.type.resolve().toTypeName(typeResolver)
                        else property.asMemberOf(schema.asStarProjectedType()).toTypeName()
                    SlotPropertyModel(fieldName, wireName, type)
                }.toList()
                report(rules.slotFields(fields.map { it.wireName }), schema)
                scopedSlots[name] = SlotModel(name, fields)
            }
        }
        val export = component.annotation(COMPONENT_ANNOTATION)?.argument("exportName") as? String ?: ""
        if (export.isNotEmpty() && (export == className.simpleName || !export.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) ||
                component.getVisibility() != Visibility.PUBLIC)) {
            logger.error("Vue component exports need a public class and a distinct JS identifier", component)
            return null
        }
        val model = ComponentModel(className, props.sortedBy { !it.required }, events, jsImport,
            if (component.getVisibility() == Visibility.INTERNAL) KModifier.INTERNAL else KModifier.PUBLIC,
            methods, exposedProperties, jsAnnotation?.argument("hasInstance") as? Boolean ?: true, slotNames, scopedSlots.values.toList(), typeParameters, export)
        rules.model(model.diagnosticSignature()) { issue, member -> report(issue, memberSources[member] ?: component) }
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
