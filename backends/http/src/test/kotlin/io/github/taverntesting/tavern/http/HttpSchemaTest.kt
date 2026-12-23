package io.github.taverntesting.tavern.http

import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.jsonSchema.impl.inspections.JsonSchemaComplianceInspection
import org.jetbrains.yaml.schema.YamlJsonSchemaHighlightingInspection

class HttpSchemaTest : BasePlatformTestCase() {
  override fun setUp() {
    super.setUp()
    myFixture.enableInspections(YamlJsonSchemaHighlightingInspection::class.java)
  }

  fun testValidHttpTest() = assertEquals(emptyList<String>(), problems(stage("status_code: 200")))

  fun testTaggedValuesAndIncludesAreValid() {
    assertEquals(emptyList<String>(), problems(stage("status_code: !anyint")))
    assertEquals(emptyList<String>(), problems(stage("json: !include body.yaml")))
    assertEquals(emptyList<String>(), problems(stage("json: !force_original_structure {a: 1}")))
  }

  fun testBackendWithoutAModuleIsNotReported() {
    val text = """
      test_name: Send a message
      paho-mqtt:
        client:
          transport: tcp
      stages:
        - name: Send it
          mqtt_publish:
            topic: /ping
          mqtt_response:
            topic: /pong
    """.trimIndent()
    assertEquals(emptyList<String>(), problems(text))
  }

  fun testOnlyTheMistakeIsReported() {
    assertEquals(listOf("abc"), problems(stage("status_code: abc")).map { it.substringBefore(":") })
    assertEquals(listOf("status_cod"), problems(stage("status_cod: 200")).map { it.substringBefore(":") })
  }

  fun testStageReferences() {
    fun reference(key: String) = "test_name: Reuse a stage\nstages:\n  - type: ref\n    $key: login"
    assertEquals(emptyList<String>(), problems(reference("id")))
    assertFalse(problems(reference("idd")).isEmpty())
  }

  fun testCompletesStageKeys() {
    myFixture.configureByText("test_x.tavern.yaml", "test_name: x\nstages:\n  - name: y\n    re<caret>")
    myFixture.completeBasic()
    assertContainsElements(myFixture.lookupElementStrings!!, "request", "response", "retry_until")
  }

  private fun stage(response: String) = """
    test_name: Get a user
    stages:
      - name: Get it
        request:
          url: "{host}/users/1"
          method: GET
        response:
          $response
  """.trimIndent()

  private fun problems(text: String): List<String> {
    myFixture.configureByText("test_x.tavern.yaml", text)
    return myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING).map { "${it.text}: ${it.description}" }
  }
}
