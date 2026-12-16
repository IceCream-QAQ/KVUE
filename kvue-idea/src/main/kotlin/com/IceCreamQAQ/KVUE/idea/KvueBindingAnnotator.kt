@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class)

package com.IceCreamQAQ.KVUE.idea

import com.IceCreamQAQ.KVUE.codegen.ide.DiagnosticData
import com.IceCreamQAQ.KVUE.codegen.ide.EditorFacts
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.openapi.components.service
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.singleVariableAccessCall
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.psi.*

class KvueBindingAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        if (element !is KtCallExpression) return
        val callee = element.calleeExpression ?: return
        val anchors = arrayListOf<PsiElement>(callee)
        val (rules, facts) = analyze(element) {
            val call = element.resolveToCall()?.singleFunctionCallOrNull() ?: return@analyze null
            val parameters = call.signature.valueParameters
            if (parameters.none { parameter -> parameter.symbol.annotations.any {
                    when (it.classId?.asFqNameString()) {
                        EditorFacts.BIND, EditorFacts.DOMAIN, EditorFacts.REQUIRED -> true
                        else -> false
                    }
                } }) return@analyze null
            val engine = element.project.service<KvueProjectService>().diagnosticsFor(element.containingKtFile, BINDING_CHECKS)
                ?: return@analyze null
            val mapping = call.valueArgumentMapping
            val required = parameters.filter { parameter ->
                parameter.symbol.annotations.any { it.classId?.asFqNameString() == EditorFacts.REQUIRED }
            }.map { it.name.asString() }
            val arguments = mapping.mapNotNull { (argument, parameter) ->
                val annotations = parameter.symbol.annotations
                val bind = annotations.find { it.classId?.asFqNameString() == EditorFacts.BIND }
                val domain = annotations.find { it.classId?.asFqNameString() == EditorFacts.DOMAIN }
                if (bind == null && domain == null) return@mapNotNull null
                val options = (domain?.arguments?.firstOrNull()?.expression as? KaAnnotationValue.ArrayValue)?.values
                    ?.mapNotNull { (it as? KaAnnotationValue.ConstantValue)?.value?.value as? String }.orEmpty()
                val binding = bind?.let {
                    val prop = it.string("prop")
                    val event = it.string("event")
                    val callback = parameters.find { p -> p.name.asString() == event }?.returnType as? KaFunctionType
                    bindingFacts(element, argument, it, prop, event, callback, parameters.any { p -> p.name.asString() == prop })
                }
                anchors.add(argument)
                EditorFacts.argument(anchors.lastIndex, parameter.name.asString(), options,
                    if (domain == null) emptyList() else expressionValues(argument), binding)
            }
            engine to EditorFacts.call(mapping.values.map { it.name.asString() }, required, arguments)
        } ?: return
        rules.annotate(holder, facts, anchors)
    }

    private fun KaSession.bindingFacts(
        call: KtCallExpression, argument: KtExpression, binding: KaAnnotation, prop: String, event: String,
        callback: KaFunctionType?, hasProp: Boolean,
    ): DiagnosticData {
        val target = KtPsiUtil.deparenthesize(argument)
        val qualified = target as? KtDotQualifiedExpression
        val reference = target is KtNameReferenceExpression || qualified?.selectorExpression is KtNameReferenceExpression
        val access = if (reference) target.resolveToCall()?.singleVariableAccessCall() else null
        val variable = access?.signature?.symbol
        val visible = if (variable is KaPropertySymbol) {
            val checker = createUseSiteVisibilityChecker(call.containingKtFile.symbol, qualified?.receiverExpression, call)
            variable.setter?.let { checker.isVisible(it) } ?: false
        } else null
        val type = access?.signature?.returnType
        return EditorFacts.binding(prop, event, binding.boolean("variadic"), binding.boolean("nativeDom"),
            reference, variable?.name?.asString(), variable?.isVal, visible,
            acceptsEvent = type?.let { callback?.parameterTypes?.firstOrNull()?.isSubtypeOf(it) },
            acceptsNullableAny = if (callback != null && type != null) builtinTypes.nullableAny.isSubtypeOf(type) else null,
            hasProp = hasProp, hasEventValue = callback?.parameterTypes?.isNotEmpty() == true,
            booleanTarget = type == builtinTypes.boolean)
    }

    /** Collect leaves of Kotlin expressions without deciding which types or literals are allowed. */
    private fun KaSession.expressionValues(expression: KtExpression): List<DiagnosticData> = buildList {
        val expanded = mutableSetOf<KtProperty>()
        fun visit(expression: KtExpression) {
            val value = KtPsiUtil.deparenthesize(expression) ?: return
            when (value) {
                is KtIfExpression -> return listOfNotNull(value.then, value.`else`).forEach(::visit)
                is KtWhenExpression -> return value.entries.mapNotNull { it.expression }.forEach(::visit)
                is KtBlockExpression -> value.statements.lastOrNull()?.let { return visit(it) }
                is KtNameReferenceExpression -> {
                    val local = value.resolveToCall()?.singleVariableAccessCall()?.signature?.symbol?.psi as? KtProperty
                    if (local != null && local.isLocal && !local.isVar && !local.hasDelegate()) {
                        local.initializer?.let {
                            if (expanded.add(local)) visit(it)
                            return
                        }
                    }
                }
                is KtDotQualifiedExpression -> (value.selectorExpression as? KtCallExpression)?.let { return visit(it) }
                is KtCallExpression -> if (value.resolveToCall()?.singleFunctionCallOrNull()?.signature?.symbol
                        ?.callableId?.asSingleFqName()?.asString() == EditorFacts.PROVIDED) {
                    value.valueArguments.firstOrNull()?.getArgumentExpression()?.let(::visit)
                    return
                }
            }
            val resolved = value.expressionType
            val type = (resolved as? KaClassType)?.classId?.asFqNameString()
            add(EditorFacts.value(type, if (type == "kotlin.String") value.evaluate()?.value as? String else null,
                resolved = resolved != null && resolved !is KaErrorType))
        }
        visit(expression)
    }
}

private fun KaAnnotation.string(name: String): String =
    ((arguments.find { it.name.asString() == name }?.expression as? KaAnnotationValue.ConstantValue)?.value?.value as? String).orEmpty()
private fun KaAnnotation.boolean(name: String): Boolean =
    ((arguments.find { it.name.asString() == name }?.expression as? KaAnnotationValue.ConstantValue)?.value?.value as? Boolean) ?: false
