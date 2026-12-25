package io.github.taverntesting.tavern

// The VS Code build also compiles this file, without the IDE, so do not import IDE classes here
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive

// Tavern allows either kind of stage. For a mistake in one, the IDE would also report every key the other lacks.
private const val STAGE_OR_REF = """
  {
    "if": {"type": "object", "required": ["type"], "properties": {"type": {"const": "ref"}}},
    "then": {"${'$'}ref": "#/definitions/stage_ref"},
    "else": {"${'$'}ref": "#/definitions/stage"}
  }
"""

/**
 * Merges schemas the way Tavern's `schema/files.py` does, then adapts the result to how Tavern validates.
 *
 * [taggedValue] matches how the editor shows a value such as `!anyint` or `!include x.yaml` to the schema.
 */
internal fun buildTavernSchema(core: String, backends: List<String>, taggedValue: String = "^!"): String {
  val merged = JsonParser.parseString(core).asJsonObject
  for (backend in backends.map { JsonParser.parseString(it).asJsonObject }) {
    for (section in listOf("properties", "definitions")) {
      backend.getAsJsonObject(section)?.let { merged.getAsJsonObject(section).addMissing(it) }
    }
  }
  for (key in listOf("stages", "finally")) {
    merged.getAsJsonObject("properties").getAsJsonObject(key)?.add("items", JsonParser.parseString(STAGE_OR_REF))
  }
  matchTavernValidation(merged, taggedValue)

  // Backends without a module here must not be reported as errors
  merged.allowKeys("^(paho-mqtt|grpc|gql)$")
  merged.getAsJsonObject("definitions").getAsJsonObject("stage")
    .allowKeys("^[a-z0-9]+_(publish|request|response)$")
  return merged.toString()
}

private fun JsonObject.addMissing(other: JsonObject) {
  for ((key, value) in other.entrySet()) {
    val existing = get(key)
    if (existing == null) {
      add(key, value)
    } else if (existing is JsonObject && value is JsonObject) {
      existing.addMissing(value)
    }
  }
}

private fun JsonObject.allowKeys(pattern: String) {
  add("patternProperties", JsonObject().apply { add(pattern, JsonObject()) })
}

/** Mirrors the custom validator in Tavern's `schema/jsonschema.py`. */
private fun matchTavernValidation(node: JsonElement, taggedValue: String) {
  if (node is JsonArray) node.forEach { matchTavernValidation(it, taggedValue) }
  if (node !is JsonObject) return

  // Tavern accepts a value that matches more than one branch
  (node.get("oneOf") as? JsonArray)?.let {
    node.remove("oneOf")
    node.add("anyOf", it)
  }

  // Editors see "!anyint" and "!include x.yaml" as strings, so accept those for every other type.
  // "type" is an object when the schema describes a key that is itself called "type".
  val type = (node.get("type") as? JsonPrimitive)?.asString
  if (type != null && type != "string") {
    node.add(
      "type",
      JsonArray().apply {
        add(type)
        add("string")
        if (type == "object") add("null")
      },
    )
    node.addProperty("pattern", taggedValue)
  }

  node.entrySet().forEach { matchTavernValidation(it.value, taggedValue) }
}
