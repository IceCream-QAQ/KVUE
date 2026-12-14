package com.IceCreamQAQ.KVUE.compiler

import com.IceCreamQAQ.KVUE.diagnostics.DiagnosticSeverity
import com.IceCreamQAQ.KVUE.diagnostics.KvueDiagnostic
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactoryToRendererMap
import org.jetbrains.kotlin.diagnostics.KtSourcelessDiagnosticFactory
import org.jetbrains.kotlin.diagnostics.Severity
import org.jetbrains.kotlin.diagnostics.rendering.BaseSourcelessDiagnosticRendererFactory
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrFile

/** Keep compiler diagnostic IDs and version-specific location reporting in the adapter. */
internal class KvueReporter(area: String) : BaseSourcelessDiagnosticRendererFactory() {
    private val factories = DiagnosticSeverity.entries.associateWith { severity ->
        KtSourcelessDiagnosticFactory("KVUE_${area}_$severity", Severity.valueOf(severity.name), this)
    }
    override val MAP by KtDiagnosticFactoryToRendererMap("KVUE") { map ->
        factories.values.forEach { map.put(it, MESSAGE_PLACEHOLDER) }
    }

    fun report(context: IrPluginContext, file: IrFile, element: IrElement, issue: KvueDiagnostic) {
        val entry = file.fileEntry
        val offset = element.startOffset.coerceAtLeast(0)
        context.reportAt(factories.getValue(issue.severity), issue.rendered, entry.name,
            entry.getLineNumber(offset) + 1, entry.getColumnNumber(offset) + 1)
    }
}
