package io.github.taverntesting.tavern

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.util.elementType
import org.jetbrains.yaml.YAMLTokenTypes
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YamlTagRecogniser

// From tavern/_core/loader.py. Keep in step with yaml.customTags in vscode/package.json.
private val TAVERN_TAGS = setOf(
  "!include", "!include_raw", "!uuid",
  "!anything", "!anynumber", "!anyint", "!anyfloat", "!anystr", "!anybool", "!anylist", "!anydict",
  "!re_match", "!re_fullmatch", "!re_search",
  "!int", "!float", "!bool", "!raw", "!approx",
  "!force_original_structure", "!force_format_include",
)

// {name}, {a.b[0]} and {name:format}, but not the escaped {{name}}
private val FORMAT_VARIABLE = Regex("""(?<!\{)\{[A-Za-z_][\w.\[\]-]*(?:![rsa])?(?::[^{}]*)?}(?!})""")

/** Lets the YAML plugin validate the contents of a tagged mapping or list. */
class TavernTagRecogniser : YamlTagRecogniser {
  override fun isRecognizedTag(tagText: String): Boolean = tagText in TAVERN_TAGS
}

class TavernAnnotator :
  Annotator,
  DumbAware {
  override fun annotate(element: PsiElement, holder: AnnotationHolder) {
    if (!holder.currentAnnotationSession.file.isTavernFile) return

    if (element.elementType == YAMLTokenTypes.TAG && element.text in TAVERN_TAGS) {
      holder.colour(element.textRange, DefaultLanguageHighlighterColors.METADATA)
    }
    if (element is YAMLScalar) {
      val start = element.textRange.startOffset
      for (match in FORMAT_VARIABLE.findAll(element.text)) {
        holder.colour(
          TextRange(match.range.first, match.range.last + 1).shiftRight(start),
          DefaultLanguageHighlighterColors.VALID_STRING_ESCAPE,
        )
      }
      findExternalFunction(element)?.let {
        holder.colour(it.moduleRange.shiftRight(start), DefaultLanguageHighlighterColors.CLASS_REFERENCE)
        holder.colour(it.functionRange.shiftRight(start), DefaultLanguageHighlighterColors.FUNCTION_CALL)
      }
    }
  }

  private fun AnnotationHolder.colour(range: TextRange, key: TextAttributesKey) {
    newSilentAnnotation(HighlightSeverity.INFORMATION).range(range).textAttributes(key).create()
  }
}
