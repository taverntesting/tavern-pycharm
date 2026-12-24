package io.github.taverntesting.tavern

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLMapping

// shortcut: Tavern's default file pattern only, read tavern-file-path-regex when someone uses a custom one
private val TAVERN_FILE_NAME = Regex(""".+\.tavern\.ya?ml""")

internal fun isTavernFileName(name: String): Boolean = TAVERN_FILE_NAME.matches(name)

internal val PsiFile.isTavernFile: Boolean
  get() = isTavernFileName(originalFile.name)

/** The name of the test whose document contains [element], or null outside a test. */
internal fun tavernTestName(element: PsiElement): String? {
  val document = PsiTreeUtil.getParentOfType(element, YAMLDocument::class.java, false) ?: return null
  val test = document.topLevelValue as? YAMLMapping ?: return null
  if (test.getKeyValueByKey("is_defaults")?.valueText.toBoolean()) return null
  return test.getKeyValueByKey("test_name")?.valueText?.takeIf { it.isNotBlank() }
}
