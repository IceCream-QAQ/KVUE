package com.IceCreamQAQ.KVUE.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageLocation
import org.jetbrains.kotlin.diagnostics.KtSourcelessDiagnosticFactory

internal fun IrPluginContext.reportAt(
    factory: KtSourcelessDiagnosticFactory, message: String, path: String, line: Int, column: Int,
) = diagnosticReporter.report(factory, message, CompilerMessageLocation.create(path, line, column, null))
