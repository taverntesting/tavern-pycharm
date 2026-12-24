package io.github.taverntesting.tavern

import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.util.TextRange
import com.intellij.patterns.PlatformPatterns.psiElement
import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceBase
import com.intellij.psi.PsiReferenceContributor
import com.intellij.psi.PsiReferenceProvider
import com.intellij.psi.PsiReferenceRegistrar
import com.intellij.psi.util.QualifiedName
import com.intellij.util.ProcessingContext
import com.jetbrains.python.psi.PyFile
import com.jetbrains.python.psi.PyUtil
import com.jetbrains.python.psi.resolve.fromFoothold
import com.jetbrains.python.psi.resolve.resolveModuleAt
import com.jetbrains.python.psi.resolve.resolveQualifiedName
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLMapping
import org.jetbrains.yaml.psi.YAMLScalar

private val EXTERNAL_FUNCTION = Regex("""([A-Za-z_][\w.]*):([A-Za-z_]\w*)""")

/** A `package.module:function` value. Ranges are relative to the scalar. */
internal class ExternalFunction(
  val module: String,
  val function: String,
  val moduleRange: TextRange,
  val functionRange: TextRange,
)

internal fun findExternalFunction(scalar: YAMLScalar): ExternalFunction? {
  val keyValue = scalar.parent as? YAMLKeyValue ?: return null
  if (keyValue.keyText != "function") return null
  // Only Tavern uses $ext, so included files with any name work. A bare "function" needs a Tavern file.
  val isExt = ((keyValue.parent as? YAMLMapping)?.parent as? YAMLKeyValue)?.keyText == "\$ext"
  if (!isExt && !scalar.containingFile.isTavernFile) return null

  val (module, function) = EXTERNAL_FUNCTION.matchEntire(scalar.textValue)?.destructured ?: return null
  val start = scalar.text.indexOf(scalar.textValue).takeIf { it >= 0 } ?: return null
  return ExternalFunction(
    module,
    function,
    TextRange.from(start, module.length),
    TextRange.from(start + module.length + 1, function.length),
  )
}

class TavernReferenceContributor : PsiReferenceContributor() {
  override fun registerReferenceProviders(registrar: PsiReferenceRegistrar) {
    registrar.registerReferenceProvider(
      psiElement(YAMLScalar::class.java),
      object : PsiReferenceProvider() {
        override fun getReferencesByElement(element: PsiElement, context: ProcessingContext): Array<PsiReference> {
          val external = findExternalFunction(element as YAMLScalar) ?: return PsiReference.EMPTY_ARRAY
          return arrayOf(
            ExternalFunctionReference(element, external.moduleRange, external.module, null),
            ExternalFunctionReference(element, external.functionRange, external.module, external.function),
          )
        }
      },
    )
  }
}

private class ExternalFunctionReference(
  element: YAMLScalar,
  range: TextRange,
  private val module: String,
  private val function: String?,
) : PsiReferenceBase<YAMLScalar>(element, range, true) {

  override fun resolve(): PsiElement? {
    val name = QualifiedName.fromDottedString(module)
    val context = fromFoothold(element)
    val modules = resolveQualifiedName(name, context).asSequence() +
      conftestRoots().flatMap { resolveModuleAt(name, it, context) }
    val files = modules.map { PyUtil.turnDirIntoInit(it) }.filterIsInstance<PyFile>()
    if (function == null) return files.firstOrNull()
    return files.flatMap { it.multiResolveName(function) }.firstNotNullOfOrNull { it.element }
  }

  /** Folders pytest puts on sys.path for each conftest.py: the first folder above it that is not a package. */
  private fun conftestRoots(): Sequence<PsiDirectory> {
    val index = ProjectFileIndex.getInstance(element.project)
    return generateSequence(element.containingFile.originalFile.containingDirectory) { it.parentDirectory }
      .takeWhile { index.isInContent(it.virtualFile) }
      .filter { it.findFile("conftest.py") != null }
      .mapNotNull { folder ->
        generateSequence(folder) { it.parentDirectory }.firstOrNull { it.findFile("__init__.py") == null }
      }
  }
}
