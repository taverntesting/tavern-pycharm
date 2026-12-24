package io.github.taverntesting.tavern

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.intellij.json.JsonFileType
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.LightVirtualFile
import com.jetbrains.jsonSchema.extension.JsonSchemaFileProvider
import com.jetbrains.jsonSchema.extension.JsonSchemaProviderFactory
import com.jetbrains.jsonSchema.extension.SchemaType
import com.jetbrains.jsonSchema.impl.JsonSchemaVersion

class TavernSchemaProviderFactory :
  JsonSchemaProviderFactory,
  DumbAware {
  override fun getProviders(project: Project): List<JsonSchemaFileProvider> = listOf(TavernSchemaProvider())
}

private class TavernSchemaProvider : JsonSchemaFileProvider {
  // TODO: read the schema from the project's installed Tavern. The bundled copy reports keys from newer
  //  versions as errors and accepts keys that older versions lack. See "Supported Tavern version" in README.md.
  // shortcut: built once per project, rebuild on extension point changes if backends must load without a restart
  private val schema by lazy {
    val core = readResource(TavernBackend::class.java.classLoader, "tavern/core.schema.json")
    val backends = TavernBackend.EP_NAME.extensionList.map { it.readSchema() }
    LightVirtualFile("tavern.schema.json", JsonFileType.INSTANCE, buildTavernSchema(core, backends))
  }

  override fun isAvailable(file: VirtualFile): Boolean = isTavernFileName(file.name)
  override fun getName(): String = "Tavern"
  override fun getSchemaFile(): VirtualFile = schema
  override fun getSchemaType(): SchemaType = SchemaType.embeddedSchema
  override fun getSchemaVersion(): JsonSchemaVersion = JsonSchemaVersion.SCHEMA_7
}

// Tavern allows either kind of stage. For a mistake in one, the IDE would also report every key the other lacks.
private const val STAGE_OR_REF = """
  {
    "if": {"type": "object", "required": ["type"], "properties": {"type": {"const": "ref"}}},
    "then": {"${'$'}ref": "#/definitions/stage_ref"},
    "else": {"${'$'}ref": "#/definitions/stage"}
  }
"""

/** Merges schemas the way Tavern's `schema/files.py` does, then adapts the result to how Tavern validates. */
internal fun buildTavernSchema(core: String, backends: List<String>): String {
  val merged = JsonParser.parseString(core).asJsonObject
  for (backend in backends.map { JsonParser.parseString(it).asJsonObject }) {
    for (section in listOf("properties", "definitions")) {
      backend.getAsJsonObject(section)?.let { merged.getAsJsonObject(section).addMissing(it) }
    }
  }
  for (key in listOf("stages", "finally")) {
    merged.getAsJsonObject("properties").getAsJsonObject(key)?.add("items", JsonParser.parseString(STAGE_OR_REF))
  }
  matchTavernValidation(merged)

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
private fun matchTavernValidation(node: JsonElement) {
  if (node is JsonArray) node.forEach(::matchTavernValidation)
  if (node !is JsonObject) return

  // Tavern accepts a value that matches more than one branch
  (node.get("oneOf") as? JsonArray)?.let {
    node.remove("oneOf")
    node.add("anyOf", it)
  }

  // The IDE sees "!anyint" and "!include x.yaml" as strings, so accept those for every other type.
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
    node.addProperty("pattern", "^!")
  }

  node.entrySet().forEach { matchTavernValidation(it.value) }
}
