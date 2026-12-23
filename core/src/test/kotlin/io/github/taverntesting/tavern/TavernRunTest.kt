package io.github.taverntesting.tavern

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.execution.ParametersListUtil
import com.jetbrains.python.run.targetBasedConfiguration.PyRunTargetVariant
import com.jetbrains.python.testing.PyTestConfiguration

class TavernRunTest : BasePlatformTestCase() {
  fun testRunsTheTestAtTheCaret() {
    val configuration = configurationFor(
      """
      test_name: First
      stages: []
      ---
      test_name: Second
      stages: [<caret>]
      """,
    )
    assertEquals(PyRunTargetVariant.CUSTOM, configuration.target.targetType)
    assertEquals(listOf("/src/test_x.tavern.yaml::Second"), arguments(configuration))
    assertEquals("pytest for Second", configuration.name)
    assertEquals("/src", configuration.workingDirectory)
  }

  fun testQuotesTheTestName() {
    val configuration = configurationFor("""test_name: <caret>It's a "quoted" [name]""")
    assertEquals(listOf("""/src/test_x.tavern.yaml::It's a "quoted" [name]"""), arguments(configuration))
  }

  fun testRunsTheWholeFileOutsideATest() {
    for (text in listOf("is_defaults: true<caret>\ntest_name: Defaults", "test_name: a::b<caret>")) {
      val configuration = configurationFor(text)
      assertEquals(PyRunTargetVariant.PATH, configuration.target.targetType)
      assertEquals("/src/test_x.tavern.yaml", configuration.target.target)
      assertEquals("", configuration.additionalArguments)
    }
  }

  fun testRecognisesItsOwnConfiguration() {
    val configuration = configurationFor("test_name: First<caret>\n---\ntest_name: Second")
    val producer = TavernRunConfigurationProducer()
    assertTrue(producer.isConfigurationFromContext(configuration, contextAtCaret()))

    myFixture.editor.caretModel.moveToOffset(myFixture.file.textLength)
    assertFalse(producer.isConfigurationFromContext(configuration, contextAtCaret()))
  }

  fun testIgnoresOtherYamlFiles() {
    myFixture.configureByText("other.yaml", "test_name: <caret>First")
    assertTrue(contextAtCaret().configurationsFromContext.orEmpty().none { it.configuration is PyTestConfiguration })
  }

  fun testGutterIconOnEachTestName() {
    myFixture.configureByText(
      "test_x.tavern.yaml",
      """
      is_defaults: true
      ---
      test_name: First
      stages:
        - name: test_name
          test_name: nested
      ---
      test_name: Second
      """.trimIndent(),
    )
    assertEquals(2, myFixture.findAllGutters().size)
  }

  private fun configurationFor(text: String): PyTestConfiguration {
    myFixture.configureByText("test_x.tavern.yaml", text.trimIndent())
    return contextAtCaret().configurationsFromContext.orEmpty()
      .map { it.configuration }.filterIsInstance<PyTestConfiguration>().single()
  }

  private fun contextAtCaret(): ConfigurationContext {
    val offset = myFixture.caretOffset
    return ConfigurationContext(myFixture.file.findElementAt(offset) ?: myFixture.file.findElementAt(offset - 1)!!)
  }

  /** Splits the arguments the way PyAbstractTestConfiguration.generateRawArguments does. */
  private fun arguments(configuration: PyTestConfiguration) =
    ParametersListUtil.parse(configuration.additionalArguments, false, true)
}
