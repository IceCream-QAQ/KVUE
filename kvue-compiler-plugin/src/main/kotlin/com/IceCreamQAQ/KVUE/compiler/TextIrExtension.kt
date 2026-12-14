@file:Suppress("DEPRECATION", "DEPRECATION_ERROR")
@file:OptIn(org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI::class)

package com.IceCreamQAQ.KVUE.compiler

import org.jetbrains.kotlin.backend.common.IrElementTransformerVoidWithContext
import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.backend.common.lower.DeclarationIrBuilder
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.IrFunctionExpressionImpl
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.isString
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.ir.util.getAnnotation
import org.jetbrains.kotlin.ir.visitors.IrElementVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

/** Run after slot extraction and binding validation, including copied default slot bodies. */
internal class TextIrExtension : IrGenerationExtension {
    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        moduleFragment.transformChildren(TextTransformer(pluginContext), null)
    }
}

private val kvui = FqName("com.IceCreamQAQ.KVUE.kvui")
private val nativeTag = kvui.child(Name.identifier("NativeTextTag"))
private val textFunction = kvui.child(Name.identifier("text"))
private val nodePackage = FqName("com.IceCreamQAQ.KVUE.vdom.knode")
private val renderFun = FqName("com.IceCreamQAQ.KVUE.vdom.RenderFun")
private val renderGroup = FqName("com.IceCreamQAQ.KVUE.vdom.RenderGroup")

private fun IrSimpleFunction.onRenderGroup(): Boolean {
    val receiver = parameters.firstOrNull() ?: return false
    return receiver.kind == IrParameterKind.ExtensionReceiver && receiver.type.classFqName == renderGroup
}

private class TextTransformer(private val context: IrPluginContext) : IrElementTransformerVoidWithContext() {
    // Older runtimes lack these entry points. Keep the unmodified DSL in that case.
    private val emit by lazy { runtimeFunction("emitTextElement", 4) }
    private val prop by lazy { runtimeFunction("textElementProp", 3) }
    private fun runtimeFunction(name: String, arity: Int) =
        context.referenceFunctions(CallableId(nodePackage, Name.identifier(name))).singleOrNull()
            ?.takeIf { it.owner.parameters.size == arity }

    override fun visitTypeOperator(expression: IrTypeOperatorCall): IrExpression {
        super.visitTypeOperator(expression)
        // Only a discarded result is safe to replace. Assigned, returned and chained nodes stay intact.
        if (expression.operator != IrTypeOperator.IMPLICIT_COERCION_TO_UNIT) return expression
        val call = expression.argument as? IrCall ?: return expression
        val tag = call.symbol.owner
        val marker = tag.getAnnotation(nativeTag) ?: return expression
        if (tag.fqNameWhenAvailable?.parent() != kvui || !tag.onRenderGroup()) return expression
        val receiver = call.arguments.firstOrNull() ?: return expression
        val index = call.arguments.lastIndex
        val sam = call.arguments[index] as? IrTypeOperatorCall ?: return expression
        if (sam.operator != IrTypeOperator.SAM_CONVERSION || sam.typeOperand.classFqName != renderFun) return expression
        val lambda = sam.argument as? IrFunctionExpression ?: return expression
        val fn = lambda.function
        val value = singleTextArgument(fn) ?: return expression
        val keys = (marker.arguments.firstOrNull() as? IrVararg)?.elements ?: return expression
        if (keys.size != index - 1) return expression
        val helper = emit ?: return expression
        val owner = currentScope?.scope?.scopeOwnerSymbol ?: return expression
        val builder = DeclarationIrBuilder(context, owner, call.startOffset, call.endOffset)
        // Nest only explicitly supplied parameters, in IR evaluation order. The generator
        // leaves a blank key for the arbitrary attributes map, which needs normal merging.
        var props: IrExpression = builder.irNull()
        for (i in 1 until index) {
            val argument = call.arguments[i] ?: continue
            val key = (keys[i - 1] as? IrConst)?.value as? String ?: return expression
            if (key.isEmpty()) return expression
            props = builder.irCall(prop ?: return expression).apply {
                arguments[0] = props
                arguments[1] = builder.irString(key)
                arguments[2] = argument
            }
        }

        // Reuse the lambda's scope and captures. Moving the read to the tag's call site would
        // change the order of reactive reads and side effects relative to sibling elements.
        fn.parameters = emptyList()
        fn.returnType = context.irBuiltIns.stringType
        fn.body = DeclarationIrBuilder(context, fn.symbol, value.startOffset, value.endOffset).irBlockBody {
            +irReturn(value)
        }
        val read = IrFunctionExpressionImpl(lambda.startOffset, lambda.endOffset,
            helper.owner.parameters.last().type, fn, IrStatementOrigin.LAMBDA)
        return builder.irCall(helper).apply {
            arguments[0] = receiver
            arguments[1] = builder.irString(tag.name.asString())
            arguments[2] = props
            arguments[3] = read
        }
    }

    private fun singleTextArgument(fn: IrSimpleFunction): IrExpression? {
        val scope = fn.parameters.singleOrNull() ?: return null
        val body = fn.body as? IrBlockBody ?: return null
        val text = body.statements.singleOrNull() as? IrCall ?: return null
        val target = text.symbol.owner
        if (target.fqNameWhenAvailable != textFunction || text.arguments.size != 2 || !target.onRenderGroup()) return null
        if ((text.arguments[0] as? IrGetValue)?.symbol != scope.symbol) return null
        if (!target.parameters.last().type.isString()) return null
        val value = text.arguments[1] ?: return null
        var needsScope = false
        value.acceptVoid(object : IrElementVisitorVoid() {
            override fun visitElement(element: IrElement) { if (!needsScope) element.acceptChildrenVoid(this) }
            override fun visitGetValue(expression: IrGetValue) {
                if (expression.symbol == scope.symbol) needsScope = true
            }
            override fun visitReturn(expression: IrReturn) {
                if (expression.returnTargetSymbol == fn.symbol) needsScope = true
                super.visitReturn(expression)
            }
        })
        return value.takeUnless { needsScope }
    }
}
