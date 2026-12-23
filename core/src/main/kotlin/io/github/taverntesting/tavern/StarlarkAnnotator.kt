package io.github.taverntesting.tavern

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.module.ModuleUtilCore
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.TextRange
import com.intellij.psi.LiteralTextEscaper
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.python.sdk.PythonSdkUtil
import org.jetbrains.yaml.psi.YAMLDocument
import org.jetbrains.yaml.psi.YAMLKeyValue
import org.jetbrains.yaml.psi.YAMLScalar
import org.jetbrains.yaml.psi.YAMLSequenceItem

private const val TIMEOUT_MS = 10_000
private val STAGE_KEYS = setOf("if", "retry_until", "fail_if")
private val GSON = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create()

/** The format of tavern/check_starlark.py: positions count characters from 1, and the end column is exclusive. */
internal class StarlarkProblem(
  val kind: String,
  val line: Int,
  val column: Int,
  val endLine: Int,
  val endColumn: Int,
  val message: String,
)

private class ScriptInput(val key: String, val script: String)

/** A script, and where to show its problems. */
internal sealed class StarlarkScript(val key: String, val text: String) {
  abstract fun locate(problem: StarlarkProblem): Pair<TextRange, String>
}

private class InlineScript(
  key: String,
  text: String,
  private val escaper: LiteralTextEscaper<*>,
  private val scalarStart: Int,
) : StarlarkScript(key, text) {

  override fun locate(problem: StarlarkProblem): Pair<TextRange, String> {
    val end = offset(problem.endLine, problem.endColumn).coerceAtLeast(1)
    // A mistake at the end of the script has no text of its own
    val start = offset(problem.line, problem.column).coerceAtMost(end - 1)
    // The end can be on the next line of the file, after its indentation, so go from the last character
    return TextRange(inFile(start), inFile(end - 1) + 1) to problem.message
  }

  private fun inFile(offset: Int) = scalarStart + escaper.getOffsetInHost(offset, escaper.relevantTextRange)

  private fun offset(line: Int, column: Int): Int {
    val lineStart = text.lineSequence().take(line - 1).sumOf { it.length + 1 }.coerceAtMost(text.length)
    // Python counts an emoji as one character, but the IDE counts it as two
    return text.offsetByCodePoints(lineStart, minOf(column - 1, text.codePointCount(lineStart, text.length)))
  }
}

private class IncludedScript(key: String, text: String, private val name: String, private val range: TextRange) :
  StarlarkScript(key, text) {

  override fun locate(problem: StarlarkProblem) =
    range to "$name:${problem.line}:${problem.column}: ${problem.message}"
}

internal class StarlarkCheck(val python: String, val scripts: List<StarlarkScript>)

/** Checks Starlark scripts with the Tavern that is installed in the project's interpreter. */
internal class StarlarkAnnotator : ExternalAnnotator<StarlarkCheck, List<List<StarlarkProblem>>>(), DumbAware {

  override fun collectInformation(file: PsiFile): StarlarkCheck? {
    if (!file.isTavernFile || !TrustedProjects.isProjectTrusted(file.project)) return null
    val sdk = PythonSdkUtil.findPythonSdk(ModuleUtilCore.findModuleForPsiElement(file)) ?: return null
    // shortcut: local interpreters only, use PyCharm's target API when someone needs Docker or SSH
    if (PythonSdkUtil.isRemote(sdk)) return null
    val scripts = findScripts(file).ifEmpty { return null }
    return StarlarkCheck(sdk.homePath ?: return null, scripts)
  }

  override fun doAnnotate(check: StarlarkCheck): List<List<StarlarkProblem>>? {
    // -P stops Python importing modules from the working directory
    val command = GeneralCommandLine(check.python, "-P", "-m", "tavern.check_starlark").withCharset(Charsets.UTF_8)
    val output = try {
      val handler = CapturingProcessHandler(command)
      handler.processInput.use { stdin ->
        stdin.write(GSON.toJson(check.scripts.map { ScriptInput(it.key, it.text) }).toByteArray())
      }
      handler.runProcess(TIMEOUT_MS)
    }
    catch (e: ExecutionException) {
      LOG.info("Could not run $command", e)
      return null
    }
    catch (e: java.io.IOException) {
      // The process ended before it read its input
      LOG.info("Could not send scripts to $command", e)
      return null
    }
    // Tavern is missing, is too old to have this command, or does not have the "scriptable" extra
    if (output.isTimeout || output.exitCode != 0) {
      LOG.debug("Starlark check failed: ${output.stderr}")
      return null
    }
    return try {
      GSON.fromJson(output.stdout, Array<Array<StarlarkProblem>>::class.java)?.map { it.toList() }
    }
    catch (e: JsonParseException) {
      LOG.info("Unexpected output from $command: ${output.stdout}", e)
      null
    }
  }

  override fun apply(file: PsiFile, problems: List<List<StarlarkProblem>>, holder: AnnotationHolder) {
    // The file has not changed since it was collected, or the IDE would have started again
    for ((script, scriptProblems) in findScripts(file).zip(problems)) {
      for (problem in scriptProblems) {
        val (range, message) = script.locate(problem)
        holder.newAnnotation(severity(problem.kind), message).range(range).create()
      }
    }
  }

  private fun severity(kind: String): HighlightSeverity = when (kind) {
    "syntax-error" -> HighlightSeverity.ERROR
    "undefined-name" -> HighlightSeverity.WEAK_WARNING
    else -> HighlightSeverity.WARNING
  }

  companion object {
    private val LOG = logger<StarlarkAnnotator>()
  }
}

internal fun findScripts(file: PsiFile): List<StarlarkScript> =
  PsiTreeUtil.findChildrenOfType(file, YAMLKeyValue::class.java).filter(::holdsScript).mapNotNull(::readScript)

private fun holdsScript(keyValue: YAMLKeyValue): Boolean = when (keyValue.keyText) {
  "control_flow" -> keyValue.isTopLevel
  in STAGE_KEYS -> {
    val stage = keyValue.parent.parent as? YAMLSequenceItem
    val stages = stage?.parent?.parent as? YAMLKeyValue
    stages != null && stages.isTopLevel && stages.keyText in setOf("stages", "finally")
  }
  else -> false
}

private val YAMLKeyValue.isTopLevel: Boolean
  get() = parent.parent is YAMLDocument

private fun readScript(keyValue: YAMLKeyValue): StarlarkScript? {
  val scalar = keyValue.value as? YAMLScalar ?: return null
  return when (scalar.tag?.text) {
    null -> {
      val escaper = scalar.createLiteralTextEscaper()
      val text = StringBuilder()
      if (!escaper.decode(escaper.relevantTextRange, text)) return null
      InlineScript(keyValue.keyText, text.toString(), escaper, scalar.textRange.startOffset)
    }
    "!include" -> {
      val name = scalar.textValue
      // shortcut: only looks beside the test, read TAVERN_INCLUDE when someone keeps scripts elsewhere
      val included = scalar.containingFile.originalFile.virtualFile?.parent?.findFileByRelativePath(name)
      val text = included?.let { PsiManager.getInstance(scalar.project).findFile(it) }?.text ?: return null
      IncludedScript(keyValue.keyText, text, name, scalar.textRange)
    }
    else -> null
  }
}
