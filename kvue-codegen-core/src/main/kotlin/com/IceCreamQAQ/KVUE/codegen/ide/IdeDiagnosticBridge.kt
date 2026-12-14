package com.IceCreamQAQ.KVUE.codegen.ide

/** A detached fact or result. Values are JDK maps, lists, strings, integers, booleans and null. */
typealias DiagnosticData = Map<String, Any?>

typealias DiagnosticSeverity = com.IceCreamQAQ.KVUE.diagnostics.DiagnosticSeverity

data class IdeDiagnostic(
    val code: String,
    val message: String,
    val anchor: Int = 0,
    val severity: DiagnosticSeverity = DiagnosticSeverity.ERROR,
)

/**
 * Diagnostics have their own protocol. In particular, an older declaration generator is
 * still useful when this entry point is absent. Rules must be pure and thread-safe.
 * Anchor 0 is the callee, delegate or slot call. Further anchors are supplied arguments.
 */
object IdeDiagnosticBridge {
    @JvmStatic fun protocolVersion(): Int = 1

    @JvmStatic fun diagnose(request: DiagnosticData): List<DiagnosticData> =
        evaluate(request).map {
            linkedMapOf("code" to it.code, "message" to it.message, "anchor" to it.anchor, "severity" to it.severity.name)
        }

    fun decode(response: Any?, anchors: Int): List<IdeDiagnostic> = (response as List<*>).map {
        val data = it as Map<*, *>
        val index = data["anchor"] as Int
        require(index in 0 until anchors) { "Invalid diagnostic anchor $index" }
        IdeDiagnostic((data["code"] as String).also { require(it.isNotBlank()) },
            (data["message"] as String).also { require(it.isNotBlank()) }, index,
            DiagnosticSeverity.valueOf(data["severity"] as String))
    }

    fun evaluate(request: DiagnosticData): List<IdeDiagnostic> {
        val issues = when (request["kind"]) {
            "component" -> componentDiagnostics(request)
            "binding" -> bindingDiagnostics(request)
            "slot" -> listOfNotNull(slotDiagnostic(request))
            "prop" -> listOfNotNull(propDiagnostic(request))
            else -> error("Unsupported diagnostic request: ${request["kind"]}")
        }
        // Version 1 keeps component messages unprefixed in the analysis-status list.
        return issues.map { IdeDiagnostic(it.code, if (request["kind"] == "component") it.message else it.rendered,
            it.anchor, it.severity) }
    }
}

internal fun DiagnosticData.text(key: String) = getValue(key) as String
internal fun DiagnosticData.flag(key: String) = getValue(key) as Boolean
@Suppress("UNCHECKED_CAST")
internal fun DiagnosticData.strings(key: String) = getValue(key) as List<String>
@Suppress("UNCHECKED_CAST")
internal fun DiagnosticData.parts(key: String) = getValue(key) as List<DiagnosticData>
