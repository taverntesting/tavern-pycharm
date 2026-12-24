package io.github.taverntesting.tavern

import com.google.gson.JsonParser
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class TavernSchemaTest : BasePlatformTestCase() {
  private val core = """
    {
      "properties": {"test_name": {"type": "string"}},
      "definitions": {"stage": {"properties": {"name": {"type": "string"}, "type": {"type": "string"}}}}
    }
  """

  fun testBackendAddsKeysWithoutReplacingCoreOnes() {
    val backend = """
      {
        "properties": {"custom": {"type": "string"}, "test_name": {"type": "integer"}},
        "definitions": {"stage": {"properties": {"custom_send": {"type": "string"}}}}
      }
    """
    val schema = JsonParser.parseString(buildTavernSchema(core, listOf(backend))).asJsonObject

    val properties = schema.getAsJsonObject("properties")
    assertEquals("""{"type":"string"}""", properties.get("test_name").toString())
    assertTrue(properties.has("custom"))
    val stage = schema.getAsJsonObject("definitions").getAsJsonObject("stage").getAsJsonObject("properties")
    assertEquals(setOf("name", "type", "custom_send"), stage.keySet())
  }

  fun testAdaptsTypesAndOneOf() {
    val backend = """
      {"properties": {"a": {"oneOf": [{"type": "integer"}, {"type": "object"}]}}}
    """
    val schema = JsonParser.parseString(buildTavernSchema(core, listOf(backend))).asJsonObject

    assertEquals(
      """{"anyOf":[{"type":["integer","string"],"pattern":"^!"},""" +
        """{"type":["object","string","null"],"pattern":"^!"}]}""",
      schema.getAsJsonObject("properties").get("a").toString(),
    )
  }
}
