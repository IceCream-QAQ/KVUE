@file:Suppress("DEPRECATION", "DEPRECATION_ERROR")
@file:OptIn(org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI::class)

package com.IceCreamQAQ.KVUE.compiler

import com.IceCreamQAQ.KVUE.diagnostics.*
import org.jetbrains.kotlin.backend.common.IrElementTransformerVoidWithContext
import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.backend.common.lower.DeclarationIrBuilder
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.builders.declarations.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.IrFunctionExpressionImpl
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.types.isSubtypeOf
import org.jetbrains.kotlin.ir.util.*
import org.jetbrains.kotlin.fir.backend.FirMetadataSource
import org.jetbrains.kotlin.fir.resolve.providers.symbolProvider
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

internal class BindingIrExtension : IrGenerationExtension {
    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        moduleFragment.transformChildren(BindingTransformer(pluginContext, moduleFragment), null)
    }
}

private class BindingTransformer(
    private val context: IrPluginContext,
    private val module: IrModuleFragment,
) : IrElementTransformerVoidWithContext() {
    private val insertions = mutableMapOf<IrVariable, MutableList<IrVariable>>()
    private val typeSystem = IrTypeSystemContextImpl(context.irBuiltIns)
    private val localDelegates = mutableMapOf<org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol, IrLocalDelegatedProperty>()
    // Keep the original checks when compiling against a runtime predating Boolean conversion.
    private val booleanUpdate by lazy {
        context.referenceFunctions(CallableId(FqName("com.IceCreamQAQ.KVUE"), Name.identifier("bindingBooleanValue"))).singleOrNull()
    }

    override fun visitLocalDelegatedProperty(declaration: IrLocalDelegatedProperty): IrStatement {
        localDelegates[declaration.getter.symbol] = declaration
        return super.visitLocalDelegatedProperty(declaration)
    }

    override fun visitBlock(expression: IrBlock): IrExpression {
        super.visitBlock(expression)
        applyInsertions(expression.statements)
        return expression
    }

    override fun visitBlockBody(body: IrBlockBody): IrBody {
        super.visitBlockBody(body)
        applyInsertions(body.statements)
        return body
    }

    private fun applyInsertions(statements: MutableList<IrStatement>) {
        val expanded = statements.flatMap { statement ->
            if (statement is IrVariable) insertions.remove(statement).orEmpty() + statement else listOf(statement)
        }
        statements.clear()
        statements.addAll(expanded)
    }

    private class Binding(
        val parameter: IrValueParameter, val prop: IrValueParameter, val event: IrValueParameter,
        val functionType: IrSimpleType, val eventArguments: List<IrType>, val variadic: Boolean,
        val target: WriteTarget, val booleanModel: Boolean,
    )

    private class WriteTarget(
        val expression: IrExpression, val anchor: IrVariable?, val setter: IrSimpleFunction?,
        val name: String?, val isVal: Boolean?, val setterVisible: Boolean?,
    )

    /** Follow immutable initializers once. Delegated reads and user calls stay opaque. */
    private fun values(argument: IrExpression): List<DomainValue> = buildList {
        val expanded = mutableSetOf<IrVariable>()
        fun visit(value: IrExpression) {
            when (value) {
                is IrWhen -> return value.branches.forEach { visit(it.result) }
                is IrBlock -> (value.statements.lastOrNull() as? IrExpression)?.let { return visit(it) }
                is IrCall -> if (value.symbol.owner.fqNameWhenAvailable?.asString() == CallDiagnostics.PROVIDED) {
                    value.arguments.firstOrNull()?.let(::visit)
                    return
                }
                is IrTypeOperatorCall -> if (value.operator == IrTypeOperator.IMPLICIT_CAST) return visit(value.argument)
                is IrGetValue -> {
                    val local = value.symbol.owner as? IrVariable
                    val initializer = local?.initializer
                    if (local != null && initializer != null && !local.isVar &&
                        (local.origin == IrDeclarationOrigin.DEFINED || local.origin == IrDeclarationOrigin.IR_TEMPORARY_VARIABLE)) {
                        if (expanded.add(local)) visit(initializer)
                        return
                    }
                }
                is IrConst -> if (value.value == null) return
                else -> Unit
            }
            add(DomainValue(value.type.classFqName?.asString(), (value as? IrConst)?.value as? String,
                resolved = value.type !is IrErrorType))
        }
        visit(argument)
    }

    override fun visitCall(expression: IrCall): IrExpression {
        super.visitCall(expression)
        val parameters = expression.symbol.owner.parameters
        if (parameters.none { it.hasAnnotation(BIND) || it.hasAnnotation(DOMAIN) || it.hasAnnotation(REQUIRED) }) return expression
        val substitutions = expression.symbol.owner.typeParameters.mapIndexedNotNull { index, parameter ->
            expression.typeArguments.getOrNull(index)?.let { parameter.symbol to it }
        }.toMap()
        val required = mutableListOf<String>()
        val supplied = mutableSetOf<String>()
        val anchors = mutableListOf<IrExpression>(expression)
        val callArguments = mutableListOf<CallArgument>()
        val bindings = mutableMapOf<IrValueParameter, Binding>()
        for (parameter in parameters) {
            val name = parameter.name.asString()
            if (parameter.hasAnnotation(REQUIRED)) required += name
            val argument = expression.arguments[parameter.indexInParameters] ?: continue
            supplied += name
            val domain = parameter.getAnnotation(DOMAIN)
            val bind = parameter.getAnnotation(BIND)
            if (domain == null && bind == null) continue
            val options = (domain?.arguments?.firstOrNull() as? IrVararg)?.elements
                ?.mapNotNull { (it as? IrConst)?.value as? String }.orEmpty()
            val facts = bind?.let {
                val propName = (it.arguments.getOrNull(0) as? IrConst)?.value as? String ?: ""
                val eventName = (it.arguments.getOrNull(1) as? IrConst)?.value as? String ?: ""
                val prop = parameters.singleOrNull { p -> p.name.asString() == propName }
                val event = parameters.singleOrNull { p -> p.name.asString() == eventName }
                val function = (event?.type?.substitute(substitutions)?.makeNotNull() as? IrSimpleType)?.takeIf { t -> t.isFunction() }
                val variadic = (it.arguments.getOrNull(2) as? IrConst)?.value == true
                val nativeDom = (it.arguments.getOrNull(3) as? IrConst)?.value == true
                val eventParameters = function?.arguments?.dropLast(1).orEmpty()
                val types = eventParameters.mapNotNull { p -> p.typeOrNull }
                val hasValue = types.isNotEmpty() && types.size == eventParameters.size
                val target = writeTarget(argument)
                val type = target.expression.type
                val facts = BindingFacts(propName, eventName, variadic, nativeDom, target.name != null, target.name, target.isVal,
                    target.setterVisible, types.firstOrNull()?.isSubtypeOf(type, typeSystem),
                    context.irBuiltIns.anyNType.isSubtypeOf(type, typeSystem), prop != null, hasValue,
                    booleanTarget = type.isBoolean() && booleanUpdate != null)
                if (prop != null && event != null && function != null && hasValue) {
                    bindings[parameter] = Binding(parameter, prop, event, function, types, variadic, target, facts.booleanModel)
                }
                facts
            }
            anchors += argument
            callArguments += CallArgument(anchors.lastIndex, name, options, if (domain == null) emptyList() else values(argument), facts)
        }
        val issues = CallDiagnostics.call(supplied, required, callArguments)
        issues.forEach { reporter.report(context, currentFile, anchors[it.anchor], it) }
        if (bindings.isEmpty() || issues.any { it.severity == DiagnosticSeverity.ERROR }) return expression

        // No mutation before all bindings have passed the same checks as the editor.
        val builder = DeclarationIrBuilder(context, currentScope!!.scope.scopeOwnerSymbol, expression.startOffset, expression.endOffset)
        return builder.irBlock(resultType = expression.type) {
            val setters = mutableMapOf<Binding, IrExpression>()
            // FIR already stages reordered named arguments. Capture the remaining arguments in order.
            for (parameter in parameters) {
                val argument = expression.arguments[parameter.indexInParameters] ?: continue
                bindings[parameter]?.let { binding ->
                    val before = mutableListOf<IrVariable>()
                    setters[binding] = makeSetter(argument, before, builder, binding)
                    before.forEach { +it }
                }
                val temporary = irTemporary(argument, "kvueArgument")
                expression.arguments[parameter.indexInParameters] = irGet(temporary)
            }
            for (binding in bindings.values) {
                var value = expression.arguments[binding.parameter.indexInParameters]!!
                if (binding.prop.type.classFqName?.asString() == "com.IceCreamQAQ.KVUE.OptionalProp") {
                    val propType = binding.prop.type.substitute(substitutions) as IrSimpleType
                    val wrappedType = propType.arguments.single().typeOrNull!!
                    val provided = this@BindingTransformer.context.referenceFunctions(CallableId(FqName("com.IceCreamQAQ.KVUE"), Name.identifier("provided"))).single()
                    value = irCall(provided, propType).apply {
                        typeArguments[0] = wrappedType
                        arguments[0] = value
                    }
                }
                expression.arguments[binding.prop.indexInParameters] = value
                expression.arguments[binding.event.indexInParameters] = setters.getValue(binding)
                expression.arguments[binding.parameter.indexInParameters] = null
            }
            +expression
        }
    }

    private fun writeTarget(argument: IrExpression): WriteTarget {
        var target = argument
        var anchor: IrVariable? = null
        while (target is IrGetValue) {
            val variable = target.symbol.owner as? IrVariable ?: break
            if (variable.origin != IrDeclarationOrigin.IR_TEMPORARY_VARIABLE || variable.initializer == null) break
            anchor = variable
            target = variable.initializer!!
        }
        while (target is IrTypeOperatorCall && target.operator in listOf(IrTypeOperator.IMPLICIT_CAST,
                IrTypeOperator.IMPLICIT_NOTNULL, IrTypeOperator.IMPLICIT_DYNAMIC_CAST)) target = target.argument
        val getter = target as? IrCall
        val property = getter?.symbol?.owner?.correspondingPropertySymbol?.owner
        val local = getter?.let { localDelegates[it.symbol] }
        val setter = property?.setter ?: local?.setter
        val variable = (target as? IrGetValue)?.symbol?.owner
        val field = (target as? IrGetField)?.symbol?.owner
        val name = (property?.name ?: local?.name ?: variable?.name ?: field?.name)?.asString()
        val isVal = when (target) {
            is IrGetValue -> (variable as? IrVariable)?.isVar != true
            is IrGetField -> field?.isFinal
            is IrCall -> (property?.isVar ?: local?.isVar) != true
            else -> null
        }
        val visible = if (getter != null) setter != null && (local != null || setterIsAccessible(setter, getter)) else null
        return WriteTarget(target, anchor, setter, name, isVal, visible)
    }

    private fun makeSetter(
        argument: IrExpression, before: MutableList<IrVariable>, outer: DeclarationIrBuilder, binding: Binding,
    ): IrExpression {
        val target = binding.target.expression
        val anchor = binding.target.anchor
        val eventTypes = binding.eventArguments
        val eventType = if (binding.variadic) context.irBuiltIns.anyNType else eventTypes.first()
        val targetType = target.type
        fun capture(receiver: IrExpression): IrExpression {
            val variable = buildVariable(currentDeclarationParent, receiver.startOffset, receiver.endOffset,
                IrDeclarationOrigin.IR_TEMPORARY_VARIABLE, Name.identifier("kvueReceiver"), receiver.type).apply { initializer = receiver }
            if (anchor != null) insertions.getOrPut(anchor) { mutableListOf() }.add(variable) else before.add(variable)
            return outer.irGet(variable)
        }
        val write: (DeclarationIrBuilder, IrExpression) -> IrExpression = when (target) {
            is IrGetValue -> {
                val variable = target.symbol.owner as IrVariable
                { builder, value -> builder.irSet(variable, value) }
            }
            is IrCall -> {
                val getter = target
                val setter = checkNotNull(binding.target.setter)
                val receivers = getter.symbol.owner.parameters.filter { it.kind != IrParameterKind.Regular }.map { parameter ->
                    val receiver = getter.arguments[parameter.indexInParameters]
                    receiver?.let { capture(it).also { captured -> getter.arguments[parameter.indexInParameters] = captured } }
                };
                { builder, value ->
                    builder.irCall(setter.symbol).apply {
                        superQualifierSymbol = getter.superQualifierSymbol
                        for (index in typeArguments.indices) typeArguments[index] = getter.typeArguments.getOrNull(index)
                        var receiverIndex = 0
                        setter.parameters.forEach { parameter ->
                            arguments[parameter.indexInParameters] = if (parameter.kind == IrParameterKind.Regular) value
                                else receivers[receiverIndex++]?.deepCopyWithSymbols()
                        }
                    }
                }
            }
            is IrGetField -> {
                val field = target.symbol.owner
                val receiver = target.receiver?.let(::capture)
                target.receiver = receiver
                { builder, value -> builder.irSetField(receiver?.deepCopyWithSymbols(), field, value) }
            }
            else -> error("Unexpected binding target after validation")
        }
        val function = context.irFactory.buildFun {
            name = Name.special("<anonymous>")
            origin = IrDeclarationOrigin.LOCAL_FUNCTION_FOR_LAMBDA
            visibility = DescriptorVisibilities.LOCAL
            returnType = context.irBuiltIns.unitType
        }.apply {
            parent = currentDeclarationParent!!
            eventTypes.forEachIndexed { index, type -> addValueParameter("value$index", type) }
        }
        val builder = DeclarationIrBuilder(context, function.symbol, argument.startOffset, argument.endOffset)
        function.body = builder.irBlockBody {
            var value: IrExpression = irGet(function.parameters.first())
            if (binding.variadic) {
                val firstValue = this@BindingTransformer.context.referenceFunctions(CallableId(FqName("com.IceCreamQAQ.KVUE"), Name.identifier("bindingUpdateValue"))).single()
                value = irCall(firstValue).apply { arguments[0] = value }
            }
            if (binding.booleanModel && !eventType.isBoolean()) {
                value = irCall(checkNotNull(booleanUpdate)).apply { arguments[0] = value }
            } else if (!eventType.isSubtypeOf(targetType, typeSystem)) {
                value = irAs(value, targetType)
            }
            +write(builder, value)
        }
        return IrFunctionExpressionImpl(argument.startOffset, argument.endOffset, binding.functionType, function, IrStatementOrigin.LAMBDA)
    }

    private fun setterIsAccessible(candidate: IrSimpleFunction, getter: IrCall): Boolean {
        val setter = candidate.resolveFakeOverride() ?: candidate
        return when (setter.visibility) {
        DescriptorVisibilities.PUBLIC -> true
        DescriptorVisibilities.INTERNAL -> {
            val ownerMetadata = setter.metadata ?: getter.symbol.owner.correspondingPropertySymbol?.owner?.metadata ?: getter.symbol.owner.metadata
            val currentModule = (currentFile.metadata as? FirMetadataSource)?.fir?.moduleData
            // Deserialized accessors may carry no IR metadata. Resolve their owning declaration in
            // the current FIR session so Kotlin's regular/friend binary modules stay distinct.
            val provider = currentModule?.session?.symbolProvider
            val ownerModule = (ownerMetadata as? FirMetadataSource)?.fir?.moduleData
                ?: setter.parentClassOrNull?.classId?.let { provider?.getClassLikeSymbolByClassId(it)?.moduleData }
                ?: setter.correspondingPropertySymbol?.owner?.fqNameWhenAvailable?.let { name ->
                    provider?.getTopLevelPropertySymbols(name.parent(), name.shortName())?.singleOrNull()?.moduleData
                }
            setter.fileOrNull in module.files || (ownerModule != null && currentModule != null &&
                (ownerModule == currentModule || ownerModule in currentModule.friendDependencies || ownerModule in currentModule.allDependsOnDependencies))
        }
        DescriptorVisibilities.PRIVATE, DescriptorVisibilities.PRIVATE_TO_THIS -> {
            val owner = setter.parent
            if (owner is IrFile) owner == currentFile
            else generateSequence(currentDeclarationParent as? IrDeclaration) { it.parent as? IrDeclaration }.any { it == owner }
        }
        DescriptorVisibilities.PROTECTED -> {
            val owner = setter.parent as? IrClass
            val enclosing = generateSequence(currentDeclarationParent as? IrDeclaration) { it.parent as? IrDeclaration }.filterIsInstance<IrClass>()
            val declaring = if (owner?.isCompanion == true) owner.parentClassOrNull else owner
            declaring != null && enclosing.any { current ->
                current.defaultType.isSubtypeOf(declaring.defaultType, typeSystem) &&
                    (owner?.isCompanion == true || getter.dispatchReceiver?.type?.isSubtypeOf(current.defaultType, typeSystem) == true)
            }
        }
        else -> false
        }
    }
}

private val BIND = FqName(CallDiagnostics.BIND)
private val DOMAIN = FqName(CallDiagnostics.DOMAIN)
private val REQUIRED = FqName(CallDiagnostics.REQUIRED)
private val reporter = KvueReporter("BINDING")
