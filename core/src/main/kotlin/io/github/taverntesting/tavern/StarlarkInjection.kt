package io.github.taverntesting.tavern

import com.intellij.codeInsight.highlighting.HighlightErrorFilter
import com.intellij.codeInspection.InspectionSuppressor
import com.intellij.codeInspection.SuppressQuickFix
import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.lang.injection.general.Injection
import com.intellij.lang.injection.general.LanguageInjectionContributor
import com.intellij.lang.injection.general.SimpleInjection
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.ElementManipulators
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import com.jetbrains.python.PythonLanguage
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YAMLScalarList

/** Colours Starlark scripts as Python, which has almost the same syntax. */
class StarlarkInjectionContributor :
  LanguageInjectionContributor,
  DumbAware {
  override fun getInjection(context: PsiElement): Injection? {
    if (!isInlineScript(context)) return null
    // PyCharm reads Python strings as they are in the file, and logs an error for "\"a\"" or a string on two lines
    val isUnchangedByYaml =
      context is YAMLScalarList || ElementManipulators.getValueText(context) == (context as YAMLScalar).textValue
    return if (isUnchangedByYaml) SimpleInjection(PythonLanguage.INSTANCE, "", "", null) else null
  }
}

/** Hides Python's inspections, which do not know Starlark's builtins, such as `load`. */
class StarlarkInspectionSuppressor :
  InspectionSuppressor,
  DumbAware {
  override fun isSuppressedFor(element: PsiElement, toolId: String): Boolean = isInsideScript(element)

  override fun getSuppressActions(element: PsiElement?, toolId: String): Array<SuppressQuickFix> =
    SuppressQuickFix.EMPTY_ARRAY
}

/** Hides Python's syntax errors, which are wrong for format variables such as `{name!r}`. */
class StarlarkErrorFilter : HighlightErrorFilter() {
  override fun shouldHighlightErrorElement(element: PsiErrorElement): Boolean = !isInsideScript(element)
}

private fun isInsideScript(element: PsiElement): Boolean =
  InjectedLanguageManager.getInstance(element.project).getInjectionHost(element)?.let(::isInlineScript) ?: false

private fun isInlineScript(element: PsiElement): Boolean {
  val keyValue = (element as? YAMLScalar)?.parent as? YAMLKeyValue ?: return false
  return element.tag == null && holdsScript(keyValue) && element.containingFile.isTavernFile
}
