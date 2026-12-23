package io.github.taverntesting.tavern

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class TavernHighlightingTest : BasePlatformTestCase() {
  private val text = """
    url: "{host:s}/users/{user.id}"
    escaped: "{{not_a_variable}}"
    json: !anything
    unknown: !other
    ${'$'}ext:
      function: helpers.auth:make_token
  """.trimIndent()

  fun testColoursTavernSyntax() {
    val colours = coloured("test_x.tavern.yaml")
    assertEquals(
      listOf("{host:s}", "{user.id}"),
      colours[DefaultLanguageHighlighterColors.VALID_STRING_ESCAPE],
    )
    assertEquals(listOf("!anything"), colours[DefaultLanguageHighlighterColors.METADATA])
    assertEquals(listOf("helpers.auth"), colours[DefaultLanguageHighlighterColors.CLASS_REFERENCE])
    assertEquals(listOf("make_token"), colours[DefaultLanguageHighlighterColors.FUNCTION_CALL])
  }

  fun testLeavesOtherYamlFilesAlone() {
    assertNull(coloured("other.yaml")[DefaultLanguageHighlighterColors.VALID_STRING_ESCAPE])
  }

  private fun coloured(name: String) = myFixture.run {
    configureByText(name, text)
    doHighlighting().filter { it.forcedTextAttributesKey != null }.groupBy({ it.forcedTextAttributesKey }, { it.text })
  }
}
