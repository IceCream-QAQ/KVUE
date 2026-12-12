@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class)

package com.IceCreamQAQ.KVUE.idea

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.singleVariableAccessCall
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.psi.*

/** Binding parameters carry the same metadata in KSP output and K2 virtual declarations. */
class KvueBindingAnnotator : Annotator {
    private data class BindingArgument(val argument: KtExpression, val prop: String, val event: String, val variadic: Boolean, val nativeDom: Boolean)
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        if (element !is KtCallExpression) return
        val issues = analyze(element) {
            val call = element.resolveToCall()?.singleFunctionCallOrNull() ?: return@analyze emptyList()
            val parameters = call.signature.valueParameters
            if (parameters.none { parameter -> parameter.symbol.annotations.any {
                    it.classId?.asFqNameString() == BIND || it.classId?.asFqNameString() == DOMAIN
                } }) return@analyze emptyList()
            val mapping = call.valueArgumentMapping
            val suppliedNames = mapping.values.map { it.name.asString() }.toSet()
            val suppliedBindings = mapping.mapNotNull { (argument, parameter) ->
                val annotation = parameter.symbol.annotations.find { it.classId?.asFqNameString() == BIND } ?: return@mapNotNull null
                BindingArgument(argument, annotation.string("prop"), annotation.string("event"), annotation.boolean("variadic"),
                    annotation.boolean("nativeDom"))
            }
            val problems = mutableListOf<Pair<PsiElement, String>>()
            for ((argument, parameter) in mapping) {
                val annotation = parameter.symbol.annotations.find { it.classId?.asFqNameString() == DOMAIN } ?: continue
                val domain = (annotation.arguments.firstOrNull()?.expression as? KaAnnotationValue.ArrayValue)?.values
                    ?.mapNotNull { ((it as? KaAnnotationValue.ConstantValue)?.value?.value as? String) }.orEmpty()
                if (domain.isEmpty()) continue
                fun accepted(expression: KtExpression): Boolean {
                    val value = KtPsiUtil.deparenthesize(expression) ?: return true
                    when (value) {
                        is KtIfExpression -> return listOfNotNull(value.then, value.`else`).all(::accepted)
                        is KtWhenExpression -> return value.entries.mapNotNull { it.expression }.all(::accepted)
                        is KtBlockExpression -> value.statements.lastOrNull()?.let { return accepted(it) }
                        is KtDotQualifiedExpression -> (value.selectorExpression as? KtCallExpression)?.let { return accepted(it) }
                        is KtCallExpression -> if (value.resolveToCall()?.singleFunctionCallOrNull()?.signature?.symbol
                            ?.callableId?.asSingleFqName()?.asString() == "com.IceCreamQAQ.KVUE.provided")
                            return value.valueArguments.firstOrNull()?.getArgumentExpression()?.let(::accepted) != false
                    }
                    return when ((value.expressionType as? KaClassType)?.classId?.asFqNameString()) {
                        null, "kotlin.Nothing", "com.IceCreamQAQ.KVUE.OptionalProp.Omitted" -> true
                        "kotlin.String" -> "string" in domain || value.evaluate()?.value?.let { "=$it" in domain } == true
                        "kotlin.Float", "kotlin.Double", "kotlin.Int", "kotlin.Byte", "kotlin.Short" -> "number" in domain
                        "kotlin.Boolean" -> "boolean" in domain
                        else -> false
                    }
                }
                if (!accepted(argument)) problems += argument to "KVUE: '${parameter.name}' requires one of ${domain.joinToString { it.removePrefix("=") }}."
            }
            for (parameter in parameters) {
                if (parameter.symbol.annotations.any { it.classId?.asFqNameString() == REQUIRED } &&
                    parameter.name.asString() !in suppliedNames && suppliedBindings.none { it.prop == parameter.name.asString() }) {
                    problems += element.calleeExpression!! to "KVUE: Required prop '${parameter.name}' needs a value or a binding."
                }
            }
            for ((argument, prop, event, variadic, nativeDom) in suppliedBindings) {
                if (suppliedBindings.count { it.prop == prop } > 1) {
                    problems += argument to "KVUE: Use only one binding alias for '$prop'."
                }
                if (prop in suppliedNames || event in suppliedNames) {
                    problems += argument to "KVUE: A binding cannot be combined with '$prop' or '$event'."
                }
                val target = KtPsiUtil.deparenthesize(argument)
                if (target !is KtNameReferenceExpression &&
                    !(target is KtDotQualifiedExpression && target.selectorExpression is KtNameReferenceExpression)) {
                    problems += argument to "KVUE: A binding needs a writable variable or property."
                    continue
                }
                val access = target.resolveToCall()?.singleVariableAccessCall() ?: continue
                val variable = access.signature.symbol
                if (variable.isVal) {
                    problems += argument to "KVUE: '${variable.name}' is read-only; a binding needs a setter."
                    continue
                }
                if (variable is KaPropertySymbol) {
                    val setter = variable.setter
                    val receiver = (target as? KtDotQualifiedExpression)?.receiverExpression
                    val visibility = createUseSiteVisibilityChecker(element.containingKtFile.symbol, receiver, element)
                    if (setter == null || !visibility.isVisible(setter)) {
                        problems += argument to "KVUE: Setter for '${variable.name}' is not accessible here."
                        continue
                    }
                }
                val callback = parameters.find { it.name.asString() == event }?.returnType as? KaFunctionType ?: continue
                val eventType = if (variadic) builtinTypes.nullableAny else callback.parameterTypes.firstOrNull() ?: continue
                val targetType = access.signature.returnType
                if (!nativeDom && !eventType.isSubtypeOf(targetType)) {
                    problems += argument to "KVUE: The update event value cannot be assigned to '${variable.name}'. Pass '$prop' and handle '$event' explicitly."
                }
            }
            problems
        }
        issues.forEach { (location, message) -> holder.newAnnotation(HighlightSeverity.ERROR, message).range(location).create() }
    }
}

private const val BIND = "com.IceCreamQAQ.KVUE.annotation.VBind"
private const val DOMAIN = "com.IceCreamQAQ.KVUE.annotation.JsDomain"
private const val REQUIRED = "com.IceCreamQAQ.KVUE.annotation.RequiredBindingProp"
private fun KaAnnotation.string(name: String): String =
    ((arguments.find { it.name.asString() == name }?.expression as? KaAnnotationValue.ConstantValue)?.value?.value as? String).orEmpty()
private fun KaAnnotation.boolean(name: String): Boolean =
    ((arguments.find { it.name.asString() == name }?.expression as? KaAnnotationValue.ConstantValue)?.value?.value as? Boolean) ?: false
