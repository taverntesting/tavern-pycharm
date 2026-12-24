package io.github.taverntesting.tavern

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.lang.injection.InjectedLanguageManager
import com.intellij.openapi.actionSystem.ActionPlaces
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.psi.PsiLanguageInjectionHost
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.python.PythonLanguage
import com.jetbrains.python.highlighting.PyHighlighter
import com.jetbrains.python.testing.PyTestConfiguration

class StarlarkInjectionTest : BasePlatformTestCase() {
  fun testInjectsPythonIntoScriptsOnly() {
    configure(
      """
      test_name: x
      stages:
        - name: a
          if: "'{name}' == 'b'"
          request:
            json:
              if: not a script
          retry_until: response.ok
      finally:
        - name: b
          fail_if: |
            x = 1
            x == 1
      control_flow: |
        for i in range(3):
          log(i)

        log("done")
      ---
      test_name: y
      control_flow: !include flow.star
      """,
    )
    assertEquals(
      listOf(
        "'{name}' == 'b'",
        "response.ok",
        "x = 1\nx == 1",
        "for i in range(3):\n  log(i)\n\nlog(\"done\")",
      ),
      injectedScripts(),
    )
  }

  fun testLeavesOtherYamlFilesAlone() {
    myFixture.configureByText("other.yaml", "control_flow: log(1)")
    assertEquals(emptyList<String>(), injectedScripts())
  }

  fun testLeavesScriptsThatYamlChangesAlone() {
    configure(
      """
      stages:
        - name: a
          if: "\"a\" == 'b'"
          retry_until: '''a'' == "b"'
          fail_if: >
            response.body == 'a
            b'
      """,
    )
    assertEquals(emptyList<String>(), injectedScripts())
    myFixture.doHighlighting()
  }

  fun testAcceptsStringsOnSeveralLines() {
    configure("control_flow: |\n  x = \"\"\"a\n    b\"\"\"\n  log('it\\'s' + \"\\\"\")\n")
    assertEquals(1, injectedScripts().size)
    // Fails if PyCharm logs an error
    myFixture.doHighlighting()
  }

  fun testColoursKeywords() {
    configure("control_flow: |\n  if True:\n    log(1)\n")
    val scheme = myFixture.editor.colorsScheme
    val colours = myFixture.doHighlighting().filter { it.text == "if" }
      .mapNotNull { it.forcedTextAttributes ?: it.forcedTextAttributesKey?.let(scheme::getAttributes) }
    assertContainsElements(colours, scheme.getAttributes(PyHighlighter.PY_KEYWORD))
  }

  fun testRunsTheTestFromInsideItsScript() {
    configure("test_name: First\nstages: []\ncontrol_flow: |\n  log(<caret>1)\n")
    val context = ConfigurationContext.getFromContext((myFixture.editor as EditorEx).dataContext, ActionPlaces.UNKNOWN)
    val configuration = context.configurationsFromContext.orEmpty()
      .map { it.configuration }.filterIsInstance<PyTestConfiguration>().single()
    assertEquals("pytest for First", configuration.name)
  }

  private fun configure(text: String) = myFixture.configureByText("test_x.tavern.yaml", text.trimIndent())

  private fun injectedScripts(): List<String> {
    val manager = InjectedLanguageManager.getInstance(project)
    return PsiTreeUtil.findChildrenOfType(myFixture.file, PsiLanguageInjectionHost::class.java)
      .flatMap { manager.getInjectedPsiFiles(it).orEmpty() }
      .map { it.first }
      // A script with several lines is listed once for each line
      .distinct()
      .onEach { assertEquals(PythonLanguage.INSTANCE, it.language) }
      .map { manager.getUnescapedText(it).trimEnd() }
  }
}
