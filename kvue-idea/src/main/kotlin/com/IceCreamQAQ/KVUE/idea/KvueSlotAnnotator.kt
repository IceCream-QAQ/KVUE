@file:OptIn(org.jetbrains.kotlin.analysis.api.KaExperimentalApi::class)

package com.IceCreamQAQ.KVUE.idea

import com.IceCreamQAQ.KVUE.codegen.ide.EditorFacts
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.openapi.components.service
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.singleVariableAccessCall
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.psi.*

class KvueSlotAnnotator : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        if (element !is KtCallExpression) return
        val (rules, facts) = analyze(element) {
            val call = element.resolveToCall()?.singleFunctionCallOrNull() ?: return@analyze null
            if (call.signature.symbol.annotations.none { it.classId?.asFqNameString() == EditorFacts.SLOT }) return@analyze null
            val engine = element.project.service<KvueProjectService>().diagnosticsFor(element.containingKtFile, SLOT_CHECKS)
                ?: return@analyze null
            val owner = PsiTreeUtil.getParentOfType(element, KtNamedFunction::class.java)
            val ownerIsSlot = owner?.symbol?.annotations?.any { it.classId?.asFqNameString() == EditorFacts.SLOT } == true
            val lambda = PsiTreeUtil.getParentOfType(element, KtLambdaExpression::class.java)
            val enclosingCall = when (val argument = lambda?.parent) {
                is KtLambdaArgument -> argument.parent as? KtCallExpression
                is KtValueArgument -> argument.parent.parent as? KtCallExpression
                else -> null
            }
            val enclosing = enclosingCall?.resolveToCall()?.singleFunctionCallOrNull()
            val parameter = enclosing?.valueArgumentMapping?.entries?.firstOrNull {
                KtPsiUtil.deparenthesize(it.key) == lambda
            }?.value
            var statement: PsiElement = element
            while (statement.parent is KtDotQualifiedExpression &&
                (statement.parent as KtDotQualifiedExpression).selectorExpression == statement) statement = statement.parent
            val body = lambda?.bodyExpression
            val direct = body != null && statement in body.statements
            val capturesLocal = direct && PsiTreeUtil.findChildrenOfType(statement, KtNameReferenceExpression::class.java).any { reference ->
                val resolved = reference.resolveToCall()
                val declaration = resolved?.singleVariableAccessCall()?.signature?.symbol?.psi
                    ?: resolved?.singleFunctionCallOrNull()?.signature?.symbol?.psi ?: return@any false
                PsiTreeUtil.isAncestor(body, declaration, true) && !PsiTreeUtil.isAncestor(statement, declaration, false)
            }
            engine to EditorFacts.slot(ownerIsSlot, enclosingCall?.let { enclosing != null },
                (parameter?.returnType as? KaClassType)?.classId?.asFqNameString(),
                (enclosing?.signature?.returnType as? KaClassType)?.classId?.asFqNameString(), direct, capturesLocal)
        } ?: return
        rules.annotate(holder, facts, listOf(element))
    }
}
