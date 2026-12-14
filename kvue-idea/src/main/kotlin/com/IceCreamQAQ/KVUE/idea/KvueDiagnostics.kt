package com.IceCreamQAQ.KVUE.idea

import com.IceCreamQAQ.KVUE.codegen.ide.DiagnosticData
import com.IceCreamQAQ.KVUE.codegen.ide.DiagnosticSeverity
import com.IceCreamQAQ.KVUE.codegen.ide.IdeDiagnostic
import com.IceCreamQAQ.KVUE.codegen.ide.IdeDiagnosticBridge
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import java.lang.reflect.Method
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.write

/**
 * Resolve one entry point during trusted import. An annotator never hands project code an
 * analysis session or a PSI element. Retiring a loader waits for active calls and detaches
 * the method even if an older published integration still points at this handle.
 */
internal class KvueDiagnostics private constructor(
    @Volatile private var method: Method?,
    @Volatile private var reason: String,
) {
    private val lifetime = ReentrantReadWriteLock()

    val status: String get() = if (method != null) "project diagnostics v1"
        else "bundled diagnostics" + if (reason.isEmpty()) "" else " ($reason)"

    fun evaluate(facts: DiagnosticData, anchors: Int = 1): List<IdeDiagnostic> {
        if (method == null || !lifetime.readLock().tryLock()) return IdeDiagnosticBridge.evaluate(facts)
        try {
            val entry = method ?: return IdeDiagnosticBridge.evaluate(facts)
            return withCodegenFallback({ problem ->
                reason = problem
                method = null
                IdeDiagnosticBridge.evaluate(facts)
            }) { IdeDiagnosticBridge.decode(entry.invoke(null, facts), anchors) }
        } finally {
            lifetime.readLock().unlock()
        }
    }

    fun retire() = lifetime.write {
        reason = "generator closed"
        method = null
    }

    companion object {
        val bundled = KvueDiagnostics(null, "")
        fun load(loader: ClassLoader, available: Boolean): KvueDiagnostics {
            if (!available) return KvueDiagnostics(null, "core has no diagnostic bridge")
            return withCodegenFallback({ reason -> KvueDiagnostics(null, reason) }) {
                val api = loader.loadClass(IdeDiagnosticBridge::class.java.name)
                check(api.getMethod("protocolVersion").invoke(null) == IdeDiagnosticBridge.protocolVersion()) {
                    "Incompatible KVUE diagnostics protocol"
                }
                KvueDiagnostics(api.getMethod("diagnose", Map::class.java), "")
            }
        }
    }
}

internal fun KvueDiagnostics.annotate(holder: AnnotationHolder, facts: DiagnosticData, anchors: List<PsiElement>) {
    for (issue in evaluate(facts, anchors.size)) {
        val severity = when (issue.severity) {
            DiagnosticSeverity.ERROR -> HighlightSeverity.ERROR
            DiagnosticSeverity.WARNING -> HighlightSeverity.WARNING
            DiagnosticSeverity.INFO -> HighlightSeverity.INFORMATION
        }
        holder.newAnnotation(severity, issue.message).range(anchors[issue.anchor]).create()
    }
}
