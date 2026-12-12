package com.IceCreamQAQ.KVUE.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.diagnostics.KtSourcelessDiagnosticFactory
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrFile

internal fun IrPluginContext.reportKvueError(
    factory: KtSourcelessDiagnosticFactory,
    file: IrFile,
    element: IrElement,
    message: String,
) {
    val entry = file.fileEntry
    val offset = element.startOffset.coerceAtLeast(0)
    reportAt(factory, "KVUE: $message", entry.name, entry.getLineNumber(offset) + 1, entry.getColumnNumber(offset) + 1)
}
