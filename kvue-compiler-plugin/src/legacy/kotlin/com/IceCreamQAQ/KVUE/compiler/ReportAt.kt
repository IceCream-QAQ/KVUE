package com.IceCreamQAQ.KVUE.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.diagnostics.KtSourcelessDiagnosticFactory

// Before 2.4.20 the IR reporter has no structured source-location argument.
internal fun IrPluginContext.reportAt(
    factory: KtSourcelessDiagnosticFactory, message: String, path: String, line: Int, column: Int,
) = diagnosticReporter.report(factory, "$message ($path:$line:$column)")
