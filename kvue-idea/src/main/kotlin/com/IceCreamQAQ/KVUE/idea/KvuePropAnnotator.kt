@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class)

package com.IceCreamQAQ.KVUE.idea

import com.IceCreamQAQ.KVUE.codegen.ide.EditorFacts
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.openapi.components.service
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPsiUtil

class KvuePropAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        if (element !is KtProperty || element.annotationEntries.isEmpty()) return
        val delegate = KtPsiUtil.deparenthesize(element.delegateExpression) ?: return
        val call = (delegate as? KtDotQualifiedExpression)?.selectorExpression ?: delegate
        if (call !is KtCallExpression) return
        val (rules, facts) = analyze(element) {
            val prop = element.symbol.annotations.find { it.classId?.asFqNameString() == EditorFacts.PROP } ?: return@analyze null
            val engine = element.project.service<KvueProjectService>().diagnosticsFor(element.containingKtFile, PROP_CHECKS)
                ?: return@analyze null
            val required = prop.arguments.find { it.name.asString() == "required" }?.expression
            val function = delegate.resolveToCall()?.singleFunctionCallOrNull()?.signature?.symbol
            engine to EditorFacts.prop(element.name.orEmpty(),
                (required as? KaAnnotationValue.ConstantValue)?.value?.value == true,
                function?.callableId?.asSingleFqName()?.asString(), call.valueArguments.size, function?.valueParameters?.size)
        } ?: return
        rules.annotate(holder, facts, listOf(delegate))
    }
}
