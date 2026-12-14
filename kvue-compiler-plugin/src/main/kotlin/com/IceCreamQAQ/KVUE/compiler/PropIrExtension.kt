@file:Suppress("DEPRECATION", "DEPRECATION_ERROR")
@file:OptIn(org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI::class)

package com.IceCreamQAQ.KVUE.compiler

import com.IceCreamQAQ.KVUE.diagnostics.CallDiagnostics
import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.jetbrains.kotlin.ir.util.*
import org.jetbrains.kotlin.ir.visitors.IrElementVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.name.FqName

internal class PropIrExtension : IrGenerationExtension {
    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        for (file in moduleFragment.files) file.acceptChildrenVoid(object : IrElementVisitorVoid() {
            override fun visitElement(element: IrElement) { element.acceptChildrenVoid(this) }
            override fun visitProperty(declaration: IrProperty) {
                super.visitProperty(declaration)
                if (!declaration.isDelegated) return
                val prop = declaration.getAnnotation(PROP) ?: return
                val delegate = declaration.backingField?.initializer?.expression as? IrCall ?: return
                val function = delegate.symbol.owner.let { it.resolveFakeOverride() ?: it }
                val regular = delegate.symbol.owner.parameters.filter { it.kind == IrParameterKind.Regular }
                val issue = CallDiagnostics.prop(declaration.name.asString(),
                    required = (prop.arguments.getOrNull(0) as? IrConst)?.value == true,
                    delegate = function.fqNameWhenAvailable?.asString(),
                    arguments = regular.count { delegate.arguments[it.indexInParameters] != null },
                    parameters = regular.size) ?: return
                reporter.report(pluginContext, file, delegate, issue)
            }
        })
    }
}

private val PROP = FqName(CallDiagnostics.PROP)
private val reporter = KvueReporter("PROP")
